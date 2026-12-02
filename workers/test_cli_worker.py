import json
import unittest
from unittest.mock import patch, MagicMock
import cli_worker

class WorkerTests(unittest.TestCase):
    def request(self):
        return dict(protocol='nextai.cli.v1', toolsAllowed=False, model='synthetic', prompt='Synthetic input', maxOutputTokens=32)

    def test_rejects_tools_and_option_injection(self):
        for changes in ({'toolsAllowed': True}, {'model': '--dangerous'}, {'maxOutputTokens': 99999}):
            with self.assertRaises(ValueError):
                cli_worker.invoke('codex', self.request() | changes)

    def test_codex_fixed_arguments_and_clean_environment(self):
        process = MagicMock()
        process.pid = 12345
        process.wait.return_value = 0
        process.stdout.read.return_value = b'{"type":"item.completed","item":{"type":"agent_message","text":"Synthetic draft"}}\n'
        with patch.dict('os.environ', {'OPENAI_API_KEY':'synthetic-key', 'UNRELATED_SECRET':'never-pass'}), patch('subprocess.Popen', return_value=process) as run, patch('os.killpg'):
            self.assertEqual(cli_worker.invoke('codex', self.request()), {'text':'Synthetic draft'})
            args = run.call_args.args[0]
            self.assertIn('shell_tool', args)
            self.assertEqual(args[-1], '-')
            self.assertNotIn('UNRELATED_SECRET', run.call_args.kwargs['env'])
            self.assertNotIn('NEXTAI_WORKER_TOKEN', run.call_args.kwargs['env'])

    def test_gemini_parses_json(self):
        process = MagicMock()
        process.pid = 12345
        process.wait.return_value = 0
        process.stdout.read.return_value = json.dumps({'response':'Synthetic draft'}).encode()
        with patch.dict('os.environ', {'GEMINI_API_KEY':'synthetic-key'}), patch('subprocess.Popen', return_value=process), patch('os.killpg'):
            self.assertEqual(cli_worker.invoke('gemini', self.request()), {'text':'Synthetic draft'})

    def test_cli_failure_and_output_overflow(self):
        process = MagicMock()
        process.pid = 12345
        for data, code in ((b'{}', 1), (b'x'*(cli_worker.LIMIT+1), 0)):
            process.stdout.read.return_value = data
            process.wait.return_value = code
            with patch.dict('os.environ', {'OPENAI_API_KEY':'synthetic-key'}), patch('subprocess.Popen', return_value=process), patch('os.killpg'), self.assertRaises(ValueError):
                cli_worker.invoke('codex', self.request())

if __name__ == '__main__':
    unittest.main()
