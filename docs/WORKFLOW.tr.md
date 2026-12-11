# NextAI · Metin ağ geçidi ve mahremiyet sınırı

[English](WORKFLOW.md) · [Türkçe](WORKFLOW.tr.md) · [Modül ana sayfası](../README.tr.md)

Belgelenmiş yerel metin pilotu; canlı sistemde mahremiyet garantisi değildir. Ağ geçidi taslak döndürür, model metnini çalıştırılmış eyleme dönüştürmez.

![İş akışının aşamaları ve durma koşulu](../assets/workflow.tr.svg)

## Algoritma

1. **Onaylı güzergâhı seç.** Yapılandırılmış sağlayıcıları bul. NextID belirtecini, kurum kapsamını ve işlem için gereken NextAI rolünü doğrula.
2. **Sınıflandırma ve politikayı denetle.** Kısıtlı veriyi reddet. Gizli veri yalnız yerel güzergâhta kalır. Üretimin açık olduğunu, gerekli onay ve sınırları doğrula.
3. **Gönderim öncesi metni koru.** Dış isteklerde NextShield belirteçlemesi zorunludur. Koruma geçmezse dur; maskesiz tekrar deneme. Yapılandırılmışsa yerelde de maskele.
4. **Yapılandırılmış modeli çalıştır.** Yalnız seçili yetkili bağlantıyı kullan. Belirteçler varsa yerel sınır içinde geri yükle; çözümleme başarısızsa dur.
5. **İnsan incelemesine taslak ver.** Gerçekte kullanılan güzergâh bilgisini ve istek kimliğini döndür. Eylem çalıştırılmaz; çıktıyı insan inceler.

## Durma koşulları

Katalog kaydı sağlayıcının canlı sağlığını kanıtlamaz. Bilinmeyen maske belirteci, NextShield kesintisi veya çözümleme hatası maskesiz tekrar denemeye yol açmamalıdır. Kanıtta ham veri ya da eşleme yayımlanmaz.

## Kabul ölçütleri (önerilen sınamalar)

- Yanlış kurum veya rol içeren kurgusal istek modele ulaşmadan reddedilsin.
- Zorunlu NextShield erişilemiyorken kurgusal istek sağlayıcıya gitmeden dursun.
- Geçerli kurgusal çıktı insan incelemesi olarak işaretlensin; kullanılan güzergâh kaydedilsin, ham içerik kaydedilmesin.

Bu belgeleme değişikliğinde çalıştırma veya canlıya alma yapılmadı.

## Kaynak ve kapsam

- İncelenen `main` commit’i: `79c95c3f61680065e682ea0a1bd710ee786ad193`.
- [API usage and privacy policy](API-USAGE.md)
- [Architecture](ARCHITECTURE.md)
- [Gateway v1 contract](gateway-v1.openapi.json)
