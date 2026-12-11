[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextAI

[İş akışı ve algoritma](docs/WORKFLOW.tr.md)

**NextLife modülü.**

![NextAI: Ortak model ve araç altyapısı](assets/module-cover.webp)

## NextLife’taki görevi

Ortak model ve araç altyapısıdır. İşlem öncesinde yetkiyi ve gereken onayı denetler.

## İlgili modüller

- [NextRole](https://github.com/human-centered-computing/nextrole/blob/main/README.tr.md) · Kimin, hangi işlemi, hangi yetki sınırları içinde yapabileceğini tanımlar.
- [NextApproval](https://github.com/human-centered-computing/nextapproval/blob/main/README.tr.md) · Yetkili insanın kararını incelenen proje sürümüyle ilişkilendirerek kaydeder.
- [NextLog](https://github.com/human-centered-computing/nextlog/blob/main/README.tr.md) · İzin verilen işlem ve güvenlik olaylarını kaydeder. Kayıt, tek başına insan faydasının kanıtı değildir.
- [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.tr.md) · NextAI üzerine kurulan uzman destek modülüdür. Kanıtları düzenler, eksikleri ve çelişkileri işaretler; karar vermez.

## Mevcut dokümantasyon

## NextLife içindeki konumu

![Ortak model ve araç altyapısı. İşlem öncesi yetkiyi ve onayı denetler.](assets/module-relationships.tr.svg)

*Tasarım ilişkileri · Çalışan entegrasyon iddiası değildir.*

## İlgili çalışmalar · NextHuman / NextHumanAI / NextAI

NextAI ortak model ve araç erişimini sağlar; yetkiyi ve onayı modelden bağımsız denetler.

[Analiz](https://github.com/human-centered-computing/nextroadmap/blob/main/NextAI/ANALYSIS.tr.md) · [NextHuman](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHuman/README.tr.md) · [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.tr.md) · [NextAgora: İş birliği ölçütleri](https://github.com/human-centered-computing/nextagora/blob/main/NextDiscussion/human-centered-transformation-architecture/governance/digital-and-ai-governance/human-ai-oversight/NEXT-HUMAN-CRITERIA.tr.md)

## Depo ve modül bağımlılıkları

- **Bağımsız ürün deposu:** [NextAI](https://github.com/human-centered-computing/nextai)
- [Framework depo kataloğu](https://github.com/human-centered-computing/nextlife-framework/blob/main/README.tr.md)

**İlgili modüller ve depolar (tasarım bağlantılarıdır; çalışan entegrasyon kanıtı değildir):**

- [NextID](https://github.com/human-centered-computing/nextid) · [Framework tanımı](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextID/README.tr.md)
- [NextRole](https://github.com/human-centered-computing/nextrole) · [Framework tanımı](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextRole/README.tr.md)
- [NextAudit](https://github.com/human-centered-computing/nextaudit) · [Framework tanımı](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextAudit/README.tr.md)
- [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [Framework tanımı](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextDeveloper/README.tr.md)

## Amaç

NextAI, NextLife platformunda sorumlu yapay zekâ servisleri, model erişimi, istem yönetimi ve insan denetimli iş akışları için planlanan uygulama çalışma alanıdır.

## Mimari

Uygulamaya özgü ayarlar, arayüzler ve entegrasyonlar burada bulunur. Ortak açık kaynak Core bileşenlerini buraya kopyalamak yerine [merkezî Core kataloğundan](https://github.com/human-centered-computing/nextlife-framework/blob/main/Core/README.tr.md) sürümleri belirlenerek kullanırız.

## Mevcut çalışma

Kişisel NextLife deposunda [mevcut NextAI uygulama klasörü](https://github.com/muratdelen/NextLife/tree/main/apps/NextAI) bulunuyor. Bu bağlantı ileride inceleme ve uyarlama için referanstır; **kaynak kodlar ve yapılandırmalar bu depoya henüz aktarılmadı**. Taşımadan önce bağımlılıklar, lisanslar, gizlilik ve sır niteliğindeki veriler gözden geçirilmelidir.

**Durum:** Yalnızca başlangıç dokümantasyonu; uygulama kodunun aktarımı yapılmadı.

## NextDeveloper entegrasyonu

NextDeveloper ilk aşamada sağlayıcıdan bağımsız yürütme sözleşmesini ve sağlayıcı adaptörlerini yönetir. NextAI gelecekte ortak yapay zekâ entegrasyon servisi olacak; sözleşmeler tekrar üretilmemeli, fabrika Codex veya başka bir modele bağlanmamalıdır. Yetenek, veri sınıfı, maliyet ve erişim politikaları istem dışında uygulanır.

## 2026-12-01 local pilot

ASSIST-only gateway, with no executed actions. An explicitly approved provider/model is required before any content leaves the service. This deployment has no configured model, as requested; manual work continues. Generated drafts require human selection/review and never submit owner scores or closure consent. See [implementation boundary and Docker commands](IMPLEMENTATION.md). Earlier framework planning remains historical; independent production review is pending.

## Merkezi AI yönetimi pilotu — 2026-12-02

Providers, Models ve Connections için kalıcı backend kayıtları ve NextLife `/nextai`
yönetim ekranı eklendi. OpenAI/Gemini/Anthropic API, Codex CLI, Gemini CLI,
Ollama/Local ve sınırlı Hybrid yedekleme desteklenir. Diğer beş yönetim menüsü planlandı.
Mevcut içerikler ve yardım uçları korundu. Yeni bağlantılar ekranda devre dışı ve
onaysız başlar. Yönetim için kurum kapsamına ek olarak NextID `nextai.manage` rolü
gerekir; rol veya canlı sağlayıcı otomatik atanmaz.

[Mimari, kurulum ve güvenlik](docs/ARCHITECTURE.md) ·
[Sağlayıcıdan bağımsız gateway v1](docs/gateway-v1.openapi.json).
Test: `mvn -f backend/pom.xml test`;
`python3 -m unittest discover -s workers -p 'test_*.py'`.

Gateway yalnızca metin üretir ve insan incelemesi gerektirir. Kayıt deposu tek
servis örneği içindir. Üretim denetim geçmişi, doğrulanmış maliyet, kotalar, canlı
sağlayıcı/CLI testleri ve tüm tüketicilerin taşınması kalan işlerdir. CLI izolasyonu,
secret ve belirteç sağlama kurulum gerektirir. Üretime dağıtım yapılmadı.

## NextDeveloper merkezi yönlendirmesi

NextDeveloper artık tüm canlı AI seçimlerini kurum kapsamlı, kısa ömürlü servis
belirteciyle NextAI kataloğu ve gateway üzerinden çalıştırır. Üretimde doğrudan veya
mock yedek bağlantı yoktur. Yerel Qwen ve Codex NextAI üzerinden doğrulandı. Google
kurulu abonelik istemcisini reddettiği için Gemini CLI devre dışıdır; bulut API
bağlantıları anahtar bekler. Ayrıntılar: [mimari](docs/ARCHITECTURE.md).

## Workspace — 2026-12-05

Dashboard, Agents, Usage ve Settings tamamlandı: kalıcı metin ajanları, gerçek gateway ölçümleri ve yönetici sınırları eklendi. Ayrıntılar: [çalışma alanı sözleşmeleri](docs/WORKSPACE.md).

## NextLife entegrasyonu — yerel pilot

Modül, NextLife ortak kabuğunda ve dört dilli arayüzünde `/nextshield` yolundadır. Tarayıcı istekleri `nextshield-api` hedefli RS256 NextID erişim belirteci, yapılandırılan `institution_id` ve tam `nextshield.view` rolünü gerektirir. `NEXTSHIELD_ISSUER`, `NEXTSHIELD_JWKS_URL`, `NEXTSHIELD_INSTITUTION_ID` ayarlanır. Ortak servis anahtarı yalnızca güvenilir NextAI çağrılarında kullanılır; tarayıcıya gönderilmez. Maskeleme, geri yükleme ve silme oturum sahibine bağlıdır. Başka kullanıcı veya servis, oturum anahtarlarını bilse de kullanıcının verilerini geri yükleyemez. [NextConfig dağıtımı](https://github.com/human-centered-computing/nextconfig/tree/main/harran.edu.tr/NextShield). Metin tespiti eksik olabilir; üretim onayı değildir.

## API doküman portalı ve gizlilik politikası

Modül API ve rehber sürümleri `/nextdeveloper/<modül-kimliği>` altında, örneğin `/nextdeveloper/nextai` adresindedir; `/nextdeveloper/docs` kurum modüllerini listeler. NextRoadmap her modülün dokümanına bağlanır. Portal commit sürümünü, kaynak dil yedeğini, yerel indirmeyi ve yayımlanmamış API bilgisini açıkça gösterir. Örnekleri çalıştırmaz, API yetkisi vermez. NextAI kurum dışı maskelemesi zorunludur; kurum içi maskeleme yönetim ayarıdır. Durdurma, dış erişim ve sınırlar eski yardım uçlarında da uygulanır. [API kullanımı](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.tr.md).
