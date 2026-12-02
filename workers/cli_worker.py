#!/usr/bin/env python3
"""Loopback-only CLI bridge. Run under a dedicated unprivileged account/container.
No host project, personal CLI home, or other service credentials should be mounted.
"""
import concurrent.futures
import hmac
import json
import os
from pathlib import Path
import re
import signal
import subprocess
import tempfile
from http.server import BaseHTTPRequestHandler, HTTPServer

LIMIT = 262144


def invoke(kind, request):
    if request.get('protocol') != 'nextai.cli.v1' or request.get('toolsAllowed') is not False:
        raise ValueError('invalid_protocol')
    model = request.get('model', '')
    prompt = request.get('prompt', '')
    tokens = request.get('maxOutputTokens')
    if (not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9._:/-]{0,149}', model)
            or not isinstance(prompt, str) or not 1 <= len(prompt) <= 12000
            or type(tokens) is not int or not 1 <= tokens <= 2048):
        raise ValueError('invalid_request')
    # The CLI output budget is advisory; enforce an independent byte/character cap below.
    prompt = f'Return only a draft, within {tokens} output tokens. Do not use tools.\n' + prompt
    with tempfile.TemporaryDirectory(prefix='nextai-cli-') as directory:
        root = Path(directory)
        env = {'PATH': os.environ.get('PATH', '/usr/local/bin:/usr/bin:/bin'),
               'HOME': directory, 'TMPDIR': directory, 'NO_COLOR': '1'}
        if kind == 'codex':
            env['CODEX_HOME'] = str(root / '.codex')
            env['CODEX_API_KEY'] = os.environ['OPENAI_API_KEY']
            (root / '.codex').mkdir()
            args = ['codex', 'exec', '--ephemeral', '--skip-git-repo-check',
                    '--sandbox', 'read-only', '--disable', 'shell_tool',
                    '--disable', 'multi_agent', '-c', 'web_search="disabled"',
                    '--model', model, '--json', '-']
        elif kind == 'gemini':
            env['GEMINI_API_KEY'] = os.environ['GEMINI_API_KEY']
            policies = root / '.gemini' / 'policies'
            policies.mkdir(parents=True)
            (policies / 'deny.toml').write_text('[[rule]]\ntoolName = "*"\ndecision = "deny"\npriority = 999\n')
            args = ['gemini', '--model', model, '--output-format', 'json', '-p', 'Respond to the input from stdin.']
        else:
            raise ValueError('unsupported_cli')
        process = subprocess.Popen(args, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                   stderr=subprocess.DEVNULL, cwd=directory, env=env, start_new_session=True)
        def collect():
            process.stdin.write(prompt.encode())
            process.stdin.close()
            data = process.stdout.read(LIMIT + 1)
            if len(data) > LIMIT:
                raise ValueError('output_limit')
            if process.wait() != 0:
                raise ValueError('cli_failed')
            return data
        pool = concurrent.futures.ThreadPoolExecutor(max_workers=1)
        try:
            raw = pool.submit(collect).result(timeout=25)
        finally:
            try:
                os.killpg(process.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass
            pool.shutdown(wait=True, cancel_futures=True)
            process.stdout.close()
        if kind == 'gemini':
            result = json.loads(raw)
            if result.get('error'):
                raise ValueError('cli_failed')
            text = result.get('response', '')
        else:
            text = ''
            for line in raw.splitlines():
                event = json.loads(line)
                if event.get('type') == 'error' or event.get('type') == 'turn.failed':
                    raise ValueError('cli_failed')
                item = event.get('item', {})
                if item.get('type') in ('command_execution', 'file_change', 'mcp_tool_call', 'web_search'):
                    raise ValueError('tool_event_denied')
                if event.get('type') == 'item.completed' and item.get('type') == 'agent_message':
                    text += item.get('text', '')
        if not isinstance(text, str) or not text.strip() or len(text) > 16000:
            raise ValueError('invalid_output')
        return {'text': text}


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass  # Never log credentials, prompts, or generated content.

    def do_POST(self):
        self.connection.settimeout(5)
        if self.path != '/generate':
            return self.reply(404, {'code': 'not_found'})
        expected = 'Bearer ' + os.environ['NEXTAI_WORKER_TOKEN']
        if not hmac.compare_digest(self.headers.get('Authorization', ''), expected):
            return self.reply(401, {'code': 'unauthorized'})
        try:
            size = int(self.headers.get('Content-Length', '0'))
            if not 1 <= size <= 65536:
                raise ValueError('invalid_size')
            result = invoke(os.environ['NEXTAI_CLI_KIND'], json.loads(self.rfile.read(size)))
        except Exception:
            return self.reply(503, {'code': 'cli_unavailable'})
        self.reply(200, result)

    def reply(self, status, body):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(data)))
        self.send_header('Cache-Control', 'no-store')
        self.end_headers()
        self.wfile.write(data)


if __name__ == '__main__':
    if len(os.environ.get('NEXTAI_WORKER_TOKEN', '')) < 32:
        raise SystemExit('NEXTAI_WORKER_TOKEN must have at least 32 characters')
    if os.environ.get('NEXTAI_CLI_KIND') not in ('codex', 'gemini'):
        raise SystemExit('Set NEXTAI_CLI_KIND to codex or gemini')
    HTTPServer(('127.0.0.1', int(os.environ.get('PORT', '8110'))), Handler).serve_forever()
