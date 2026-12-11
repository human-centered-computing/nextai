[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextAI

[سير العمل والخوارزمية (بالإنجليزية)](docs/WORKFLOW.md)

**وحدة NextLife.**

![NextAI · وحدة NextLife](assets/module-cover.webp)

## الدور في NextLife

بنية تحتية مشتركة للنماذج والأدوات تتحقق من الصلاحيات والموافقات المطلوبة قبل تنفيذ الإجراءات.

![NextAI · مخطط علاقات الوحدة](assets/module-relationships.shared.svg)

*يعرض المخطط علاقات التصميم، ولا يثبت وجود تكامل تشغيلي.*

## الوحدات ذات الصلة

- [NextRole](https://github.com/human-centered-computing/nextrole/blob/main/README.ar.md) · يحدد من يحق له تنفيذ كل إجراء، وضمن أي نطاق.
- [NextApproval](https://github.com/human-centered-computing/nextapproval/blob/main/README.ar.md) · يسجل قرار الشخص المخوّل بشأن نسخة المشروع التي خضعت للمراجعة.
- [NextLog](https://github.com/human-centered-computing/nextlog/blob/main/README.ar.md) · يسجل الأحداث التشغيلية والأمنية المصرّح بها. والسجل ليس دليلًا على تحقق منفعة للناس.
- [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.ar.md) · دعم متخصص مبني على NextAI ينظم الأدلة وينبّه إلى الثغرات أو التناقضات. لا يتخذ القرارات.

## الوثائق الحالية

> تم إعداد هذا المستودع الخاص استنادًا إلى مواصفات إطار العمل. يتطلب التنفيذ والإصدار والجاهزية التشغيلية مراجعة مستقلة. وتُحفظ المواد الأصلية وسجلها في إطار العمل.
>
> [المواصفات المصدرية](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextAI/README.ar.md) · [التخطيط والتحليل](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAI)

> **معيار التوطين:** الإنجليزية هي اللغة المرجعية والافتراضية والاحتياطية؛ والألمانية والتركية والعربية ترجمات إلزامية قابلة للاختيار. يجوز الاحتفاظ باللغات الإضافية الموجودة. راجع [سياسة HCC](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md#10-multilingual-and-universal-design).

## المستودع واعتماديات الوحدات

- **مستودع المنتج المستقل:** [NextAI](https://github.com/human-centered-computing/nextai)
- [دليل مستودعات إطار العمل](https://github.com/human-centered-computing/nextlife-framework/blob/main/README.ar.md)

**الوحدات والمستودعات المرتبطة (مراجع تصميمية وليست دليلًا على تكامل عامل):**

- [NextID](https://github.com/human-centered-computing/nextid) · [مواصفات إطار العمل](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextID/README.ar.md)
- [NextRole](https://github.com/human-centered-computing/nextrole) · [مواصفات إطار العمل](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextRole/README.ar.md)
- [NextAudit](https://github.com/human-centered-computing/nextaudit) · [مواصفات إطار العمل](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextAudit/README.ar.md)
- [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [مواصفات إطار العمل](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextDeveloper/README.ar.md)

## الغرض

NextAI هو مساحة عمل تطبيق ضمن NextLife مخصصة لـخدمات الذكاء الاصطناعي المسؤولة والوصول إلى النماذج والمطالبات وسير العمل بمشاركة بشرية.

## الهندسة المعمارية

تندرج هنا الإعدادات والواجهات والتكاملات الخاصة بالتطبيق. يجب أن تبقى مكونات Core المشتركة مفتوحة المصدر ذات إصدارات مستقلة وأن تتم الإشارة إليها عبر [دليل Core المركزي](https://github.com/human-centered-computing/nextlife-framework/blob/main/Core/README.md) بدلًا من نسخها إلى هذه الوحدة.

## العمل الحالي

يحتوي مستودع NextLife الشخصي على [مساحة عمل تطبيق NextAI القائمة](https://github.com/muratdelen/NextLife/tree/main/apps/NextAI). وهي مرجع للتقييم والترحيل لاحقًا؛ **لم يُنسخ كودها المصدري أو إعداداتها إلى هنا بعد**. راجع التبعيات والتراخيص والخصوصية والأسرار قبل أي ترحيل.

**الحالة:** هيكل توثيقي فقط؛ لا يحتوي هذا المستودع بعد على تنفيذ التطبيق المُرحّل.

## التكامل مع NextDeveloper

يمتلك NextDeveloper في البداية عقد التنفيذ المستقل عن المزود والمحولات الخاصة بالمزودين. وNextAI هو خدمة التكامل المشتركة المستقبلية للذكاء الاصطناعي؛ تجنّب تكرار عقود المزودين أو ربط المصنع بـ Codex أو نموذج آخر. طبّق سياسات القدرات وتصنيف البيانات والتكلفة والوصول خارج المطالبات.

## 2026-12-01 local pilot

ASSIST-only gateway, with no executed actions. An explicitly approved provider/model is required before any content leaves the service. This deployment has no configured model, as requested; manual work continues. Generated drafts require human selection/review and never submit owner scores or closure consent. See [implementation boundary and Docker commands](IMPLEMENTATION.md). Earlier framework planning remains historical; independent production review is pending.

## تجربة الإدارة المركزية للذكاء الاصطناعي — 2026-12-02

أضيف سجل خلفي دائم وواجهة إدارة في NextLife على `/nextai` لأقسام Providers وModels
وConnections. تشمل الاتصالات OpenAI/Gemini/Anthropic API وCodex CLI وGemini CLI
وOllama/Local والتحويل الاحتياطي Hybrid المحدود. الأقسام الخمسة الأخرى مخططة.
حُفظت المحتويات ومسارات المساعدة الحالية. تبدأ الاتصالات الجديدة معطّلة وغير معتمدة.
تتطلب الإدارة دور NextID `nextai.manage` ونطاق المؤسسة؛ لا تُمنح أدوار أو موافقات
مزودين فعليين تلقائيًا.

[المعمارية والتشغيل والأمان](docs/ARCHITECTURE.md) ·
[عقد gateway v1 المستقل عن المزود](docs/gateway-v1.openapi.json).
الاختبارات: `mvn -f backend/pom.xml test`؛
`python3 -m unittest discover -s workers -p 'test_*.py'`.

تنتج البوابة مسودات نصية تتطلب مراجعة بشرية. يدعم السجل نسخة خدمة واحدة.
يبقى سجل التدقيق الإنتاجي والتحقق من التكاليف والحصص واختبارات المزودين وCLI الفعلية
ونقل جميع المستهلكين. يتطلب عزل CLI وتوفير الأسرار والرموز إعدادًا تشغيليًا.
لم يُنفذ نشر إنتاجي.

## توجيه NextDeveloper المركزي

تُنفّذ جميع اختيارات الذكاء الاصطناعي الفعلية في NextDeveloper عبر كتالوج NextAI
وبوابته بهوية خدمة مؤسسية قصيرة العمر. عُطّل الرجوع المباشر أو التجريبي في وضع
الإنتاج. تم التحقق من Qwen المحلي وCodex عبر NextAI. اتصال Gemini CLI معطّل لأن
Google يرفض عميل الاشتراك المثبت؛ وتتطلب واجهات السحابة مفاتيح. انظر
[المعمارية](docs/ARCHITECTURE.md).

## Workspace — 2026-12-05

تم تنفيذ Dashboard وAgents وUsage وSettings مع ملفات نصية دائمة وقياسات البوابة وحدود المشغل. راجع [عقود مساحة العمل](docs/WORKSPACE.md).

## تكامل NextLife — نموذج محلي

تتوفر الوحدة في واجهة NextLife المشتركة بأربع لغات عبر `/nextshield`. تتطلب طلبات المتصفح رمز NextID موقّعًا بخوارزمية RS256 للجمهور `nextshield-api` مع `institution_id` المحدد وصلاحية `nextshield.view`. اضبط `NEXTSHIELD_ISSUER` و`NEXTSHIELD_JWKS_URL` و`NEXTSHIELD_INSTITUTION_ID`. يبقى سر الخدمة لاستدعاءات NextAI الموثوقة فقط ولا يُرسل للمتصفح. ترتبط الجلسة بصاحبها المعتمد؛ لا يمكن لمستخدم آخر أو خدمة أخرى استعادة بياناتها حتى مع مفاتيح الجلسة. [NextConfig](https://github.com/human-centered-computing/nextconfig/tree/main/harran.edu.tr/NextShield). الكشف النصي غير مكتمل ولا يعني ذلك الموافقة على الإنتاج.

## بوابة وثائق API وسياسة الخصوصية

تتوفر عقود API والأدلة ذات الإصدارات عبر `/nextdeveloper/<module-id>` مثل `/nextdeveloper/nextai`، وتعرض `/nextdeveloper/docs` وحدات المؤسسة. يربط NextRoadmap كل وحدة بوثائقها. تُعرض مراجعة المصدر واللغة الأصلية والتنزيل المحلي وغياب عقد API بوضوح. لا تُنفذ الأمثلة ولا تُمنح صلاحيات API. إخفاء NextAI الخارجي إلزامي، والإخفاء الداخلي إعداد إداري. تسري قيود الإيقاف والوصول الخارجي والحجم أيضًا على المساعدة القديمة. [دليل API بالإنجليزية](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).

## أعمال ذات صلة · NextHuman / NextHumanAI / NextAI

يوفر NextAI وصولًا مشتركًا إلى النماذج والأدوات، ويتحقق من الصلاحيات والموافقات خارج النموذج.

[التحليل](https://github.com/human-centered-computing/nextroadmap/blob/main/NextAI/ANALYSIS.ar.md) · [NextHuman](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHuman/README.ar.md) · [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.ar.md) · [Next Agora: معايير التعاون](https://github.com/human-centered-computing/nextagora/blob/main/NextDiscussion/human-centered-transformation-architecture/governance/digital-and-ai-governance/human-ai-oversight/NEXT-HUMAN-CRITERIA.ar.md)
