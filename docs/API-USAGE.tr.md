# NextAI API kullanım ve gizlilik sözleşmesi

Yerel metin pilotudur. Geliştirici adresi: `/nextdeveloper/nextai`. [Tam İngilizce sözleşme](API-USAGE.md) ve [OpenAPI](gateway-v1.openapi.json) uygulanmış alanları tanımlar. Araç/işlem yürütme, sesli ajan veya dinamik NextEthics onayı uygulanmış değildir.

## Kullanım sırası

1. Tüm modüller modelleri NextAI üzerinden kullanır; ayrı sağlayıcı anahtarı veya doğrudan dış model çağrısı açmaz.
2. NextID kullanıcı oturumu için Authorization Code + PKCE; güvenilir servis için kurumca sağlanan client_credentials kullanılır. İmza, veren, süre, `nextai-api` hedefi, kurum kapsamı ve tam işlem rolü doğrulanır. Tarayıcıya servis sırrı verilmez.
3. `GET /api/nextai/gateway/v1/providers` ile tanımlı rotaları okuyun. `nextai.view` gerekir. Etkin/onaylı rota seçimi, gerçek sağlık testi değildir.
4. `POST /api/nextai/gateway/v1/providers/{id}/generate` ile isteği gönderin. `nextai.create` gerekir. Gövde: module, purpose, dataClassification, text, maxOutputTokens. Rota kimliği kurum tanımından gelir; tahmin edilmez.
5. `text` çıktısını insan inceler; requestId, modelId, connectionId, fallbackUsed ve requiresHumanReview alanlarını koruyun. Çıktı doğrulanmış karar değildir; executedActions boştur.

```json
{"module":"NextDeveloper","purpose":"technical_review","dataClassification":"INTERNAL","text":"Kurgusal teknik örneği özetle.","maxOutputTokens":256}
```

Başlık `Authorization: Bearer <kısa ömürlü NextID belirteci>` biçimindedir. Gerçek belirteç/anahtar örneğe, Git'e, loga veya modele yazılmaz. Ayrı model/bağlantı seçimi gerekiyorsa `POST /api/nextai/gateway/v1/generate` gövdesine kayıtlı modelId ve connectionId eklenir. Ajanlar da aynı kapıdan geçer.

## Otomatik maskeleme

Dış API ve abonelik CLI yollarında maskeleme zorunlu ve otomatiktir; kullanıcı kapatamaz. Amaç/talimat dahil hazırlanmış istemin tamamı NextShield'den geçer. Sözlük ve geri çözme anahtarı kurumda kalır; gelen yanıt içeride çözülür. Hata halinde ham dış istek yapılmaz.

Kurum içi modellerde `localMaskingEnabled`, yalnızca `nextai.manage` yetkisiyle değişir. False mevcut yerel davranışı korur; true yerel işlemi de NextShield'e bağlar. Eski kayıt dosyasında alan yoksa false yüklenir. Eski istemci PUT isteğinde alanı göndermezse mevcut değer korunur; yalnızca yönetici tarafından açıkça gönderilen true/false değiştirir. CONFIDENTIAL yalnızca yerel, RESTRICTED yasak kalır; maskeleme veri sınıfını düşürmez. `generationEnabled=false` yeni üretimi; `externalEnabled=false` dış uçları, Hybrid dalları ve eski yardım uçlarını durdurur. Maskeleme kapatma seçeneği oluşturmaz.

## Ayarlar ve diğer uçlar

`GET/PUT /settings`: generationEnabled, externalEnabled, maxInputCharacters (1–16000), maxOutputTokens (1–8192), localMaskingEnabled. Yazma için nextai.manage gerekir. GET ile gelen ayarları okuyup yalnızca amaçlanan alanları değiştirin. Eski yardım uçlarının çıktı sınırı min(512, ayarlı sınır) olur.

`GET /policy` zorunlu dış maskeleme ve kurum içi çözme politikasını bildirir. `/registry/providers`, `/models`, `/connections`, `/agents`, `/dashboard`, `/usage` yönetim okumalarıdır. Sağlayıcı/model/bağlantı, ajan ve ayar yazma ile bağlantı testi nextai.manage ister. `/agents/{id}/generate` nextai.create ister. Ayrıntılı profiller için [WORKSPACE](WORKSPACE.md).

`/assist` ve `/voice/suggest` eski metin yardım uçlarıdır; ses akışı değildir. Yeni istemciler veri sınıflı kapıyı kullanır. `/voice/suggest` sınıflandırma alanı taşımadığından gizli/yasak anlatılar için kullanılmamalıdır.

400: isteği/rota/sınıf/sınırı düzeltin. 401: NextID oturumunu yenileyin. 403: rol veya kurum kapsamı yoktur. 429: eşzamanlılık sınırı. 503: sağlayıcı/maskeleme/geri çözme başarısız; onaylı yerel yol kullanın veya durun. Doğrudan dış model yedeği açmayın. İdempotency ve yinelenen ücret güvencesi yoktur; belirsiz sonucu körlemesine yeniden göndermeyin.

Maskeleme eksik tespit yapabilir. Geri çevrilebilir takma adlandırma anonimlik değildir; otomatik tespit insan onayı değildir. Hassas üretim için çok dilli kalite ölçümü, gerçek sentetik ağ yükü denetimi, dinamik kural/amaç onayı ve bağımsız inceleme hâlâ gereklidir.
