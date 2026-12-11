[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextAI

[Ablauf und Algorithmus (Englisch)](docs/WORKFLOW.md)

**NextLife-Modul.**

![NextAI: Gemeinsame Modell- und Werkzeuginfrastruktur](assets/module-cover.webp)

## Rolle in NextLife

Gemeinsame Infrastruktur für Modelle und Werkzeuge. Sie prüft vor einer Handlung die Berechtigung und die erforderliche Freigabe.

## Zugehörige Module

- [NextRole](https://github.com/human-centered-computing/nextrole/blob/main/README.de.md) · Legt fest, wer welche Handlungen in welchem Rahmen ausführen darf.
- [NextApproval](https://github.com/human-centered-computing/nextapproval/blob/main/README.de.md) · Dokumentiert die Entscheidung der befugten Person zur geprüften Projektfassung.
- [NextLog](https://github.com/human-centered-computing/nextlog/blob/main/README.de.md) · Protokolliert autorisierte Betriebs- und Sicherheitsereignisse. Ein Protokoll ist kein Nachweis eines Nutzens für Menschen.
- [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.de.md) · Spezialisierte Unterstützung auf Basis von NextAI. Sie ordnet Nachweise, weist auf Lücken oder Widersprüche hin und trifft keine Entscheidungen.

## Vorhandene Dokumentation

> Dieses private Repository wurde anhand der Framework-Spezifikation eingerichtet. Implementierung, Veröffentlichung und Betriebsreife erfordern eine gesonderte Prüfung. Originalmaterial und Historie bleiben im Framework erhalten.
>
> [Quellspezifikation](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextAI/README.de.md) · [Planung und Analyse](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAI)

> **Lokalisierungsstandard:** Englisch ist die maßgebliche Standard- und Ausweichsprache; Deutsch, Türkisch und Arabisch sind obligatorische auswählbare Übersetzungen. Bestehende zusätzliche Sprachen können beibehalten werden. Siehe [HCC-Richtlinie](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md#10-multilingual-and-universal-design).

## Rolle in NextLife

![Gemeinsame Modell- und Werkzeuginfrastruktur. Prüft vorab Berechtigung und Freigabe.](assets/module-relationships.de.svg)

*Vorgesehene Beziehungen · Kein Nachweis einer laufenden Integration.*

## Repository und Modulabhängigkeiten

- **Eigenständiges Produkt-Repository:** [NextAI](https://github.com/human-centered-computing/nextai)
- [Framework-Repository-Katalog](https://github.com/human-centered-computing/nextlife-framework/blob/main/README.de.md)

**Verbundene Module und Repositories (Entwurfsreferenzen, kein Nachweis laufender Integrationen):**

- [NextID](https://github.com/human-centered-computing/nextid) · [Framework-Spezifikation](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextID/README.de.md)
- [NextRole](https://github.com/human-centered-computing/nextrole) · [Framework-Spezifikation](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextRole/README.de.md)
- [NextAudit](https://github.com/human-centered-computing/nextaudit) · [Framework-Spezifikation](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextAudit/README.de.md)
- [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [Framework-Spezifikation](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextDeveloper/README.de.md)

## Zweck

NextAI ist der NextLife-Anwendungsarbeitsbereich für verantwortungsvolle KI-Dienste, Modellzugriff, Prompts und Workflows mit menschlicher Beteiligung.

## Architektur

Anwendungsspezifische Konfiguration, Schnittstellen und Integrationen gehören hierher. Gemeinsame Open-Source-Core-Komponenten bleiben unabhängig versioniert und werden über den zentralen [Core-Katalog](https://github.com/human-centered-computing/nextlife-framework/blob/main/Core/README.md) referenziert, statt in dieses Modul kopiert zu werden.

## Bestehende Arbeiten

Das persönliche NextLife-Repository enthält einen [bestehenden NextAI-Anwendungsarbeitsbereich](https://github.com/muratdelen/NextLife/tree/main/apps/NextAI). Er dient als Referenz für spätere Bewertung und Migration; **sein Quellcode und seine Konfiguration wurden noch nicht hierher kopiert**. Prüfen Sie Abhängigkeiten, Lizenzen, Datenschutz und Geheimnisse vor jeder Migration.

**Status:** Nur Dokumentationsgerüst; dieses Repository enthält noch keine migrierte Anwendungsimplementierung.

## NextDeveloper-Integration

NextDeveloper verwaltet zunächst seinen anbieterneutralen Ausführungsvertrag und anbieterspezifische Adapter. NextAI ist der künftige gemeinsame KI-Integrationsdienst; Anbieterverträge dürfen nicht dupliziert und die Fabrik nicht an Codex oder ein anderes Modell gekoppelt werden. Richtlinien zu Fähigkeiten, Datenklassifizierung, Kosten und Zugriff sind außerhalb von Prompts durchzusetzen.

## 2026-12-01 local pilot

ASSIST-only gateway, with no executed actions. An explicitly approved provider/model is required before any content leaves the service. This deployment has no configured model, as requested; manual work continues. Generated drafts require human selection/review and never submit owner scores or closure consent. See [implementation boundary and Docker commands](IMPLEMENTATION.md). Earlier framework planning remains historical; independent production review is pending.

## Pilot für zentrale KI-Verwaltung — 2026-12-02

Providers, Models und Connections verfügen nun über ein persistentes Backend-Register
und eine NextLife-Verwaltung unter `/nextai`. Unterstützt werden OpenAI/Gemini/Anthropic
API, Codex CLI, Gemini CLI, Ollama/Local und begrenztes Hybrid-Fallback. Die übrigen
fünf Verwaltungsmenüs sind geplant. Bestehende Inhalte und Assistenz-Endpunkte bleiben
erhalten. Neue Verbindungen starten deaktiviert und ohne Genehmigung. Die Verwaltung
erfordert die NextID-Rolle `nextai.manage` und den Institutionsbereich; Rollen und
Live-Anbieter werden nicht automatisch freigeschaltet.

[Architektur, Betrieb und Sicherheit](docs/ARCHITECTURE.md) ·
[Anbieterneutraler Gateway-v1-Vertrag](docs/gateway-v1.openapi.json).
Tests: `mvn -f backend/pom.xml test`;
`python3 -m unittest discover -s workers -p 'test_*.py'`.

Das Gateway liefert Textentwürfe zur menschlichen Prüfung. Das Register unterstützt
eine Instanz. Produktions-Audithistorie, verifizierte Kosten, Quoten, Live-Anbieter-/CLI-Tests
und die Migration aller Verbraucher stehen aus. CLI-Isolation sowie Secret- und
Token-Bereitstellung erfordern Betriebskonfiguration. Kein Produktions-Deployment.

## Zentrale NextDeveloper-Anbindung

NextDeveloper verwendet für alle Live-KI-Auswahlen den NextAI-Katalog und das Gateway
mit kurzlebiger institutionsgebundener Dienstidentität. Direkte und Mock-Fallbacks
sind im Produktivmodus deaktiviert. Local Qwen und Codex wurden über NextAI getestet.
Google lehnt den installierten Gemini-CLI-Abonnementclient ab; die Verbindung bleibt
deaktiviert. Cloud-APIs benötigen Schlüssel. Siehe [Architektur](docs/ARCHITECTURE.md).

## Workspace — 2026-12-05

Dashboard, Agents, Usage und Settings sind implementiert: persistente Textprofile, Gateway-Messungen und Betreibergrenzen. Siehe [Workspace-Verträge](docs/WORKSPACE.md).

## NextLife-Integration — lokaler Pilot

Das Modul ist unter `/nextshield` in der gemeinsamen NextLife-Oberfläche in vier Sprachen verfügbar. Browseranfragen benötigen ein RS256-NextID-Zugriffstoken mit Zielgruppe `nextshield-api`, konfigurierter `institution_id` und Rolle `nextshield.view`. Konfigurieren Sie `NEXTSHIELD_ISSUER`, `NEXTSHIELD_JWKS_URL` und `NEXTSHIELD_INSTITUTION_ID`. Das gemeinsame Dienstgeheimnis bleibt ausschließlich bei vertrauenswürdigen NextAI-Aufrufen. Sitzungen sind an ihren authentifizierten Eigentümer gebunden; andere Benutzer oder Dienste können sie auch mit den Sitzungsschlüsseln nicht wiederherstellen. Kein Dienstgeheimnis gelangt in den Browser. [NextConfig](https://github.com/human-centered-computing/nextconfig/tree/main/harran.edu.tr/NextShield). Die Texterkennung bleibt unvollständig; keine Produktionsfreigabe.

## API-Dokumentationsportal und Datenschutz

Versionierte API-Dokumente und Leitfäden stehen unter `/nextdeveloper/<modul-id>`, etwa `/nextdeveloper/nextai`; `/nextdeveloper/docs` listet die Institutionsmodule. NextRoadmap verlinkt jedes Modul. Das Portal zeigt Quellrevision, Sprachfallback, lokale Downloads und fehlende API-Verträge ausdrücklich an. Es führt keine Beispiele aus und erteilt keine API-Rechte. Externe NextAI-Maskierung ist verpflichtend; interne Maskierung ist eine Verwaltungseinstellung. Pause, externe Freigabe und Grenzen gelten auch für ältere Assistenzendpunkte. [API-Nutzung, Englisch](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).

## Verwandte Arbeiten · NextHuman / NextHumanAI / NextAI

NextAI stellt den gemeinsamen Zugang zu Modellen und Werkzeugen bereit und prüft Berechtigungen und Freigaben außerhalb des Modells.

[Analyse](https://github.com/human-centered-computing/nextroadmap/blob/main/NextAI/ANALYSIS.de.md) · [NextHuman](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHuman/README.de.md) · [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.de.md) · [NextAgora: Kriterien für die Zusammenarbeit](https://github.com/human-centered-computing/nextagora/blob/main/NextDiscussion/human-centered-transformation-architecture/governance/digital-and-ai-governance/human-ai-oversight/NEXT-HUMAN-CRITERIA.de.md)
