# DSH Automations — DeepSeek Harness داخل HEROES

> عقيدة v45: قدرات من dsh-Go وdsh-TUI وds-harness-remote وdsh-go-market وworking-activity، منقولة نظيفة (clean-room) إلى HEROESGPT.

## الأدوات

| أداة | متى تستخدمها |
|---|---|
| `dsh_status()` | أول فحص دائمًا: حالة المحرك المحلي + الأجهزة المقترنة + الإضافات |
| `dsh_engine(action=prepare)` | تجهيز جسر dsh-go في صندوق لينكس قبل أول جلسة |
| `dsh_engine(action=exec|session, script)` | تشغيل سكربت DSH محليًا — الإصلاح الذاتي (126/127) تلقائي |
| `dsh_engine(action=stop)` | إنهاء الجلسة |
| `dsh_remote_pair(code)` | اقتران مع حاسوب المستخدم من رمز الاقتران |
| `dsh_remote_call(host,method,params)` | تفويض عمل للمضيف (shell.exec/fs.write يطلب موافقة المستخدم أولًا) |
| `dsh_market(action, query/name)` | السوق: search/list/install/verify/installed |

## قواعد صارمة

1. **البصمة أولًا**: بعد أي اقتران، اقرأ بصمة الهوية للمستخدم واطلب تأكيدها قبل أي نداء كتابي.
2. **الكتابة بموافقة**: `fs.write` و`shell.exec` عن بُعد = اسأل المستخدم أولًا دائمًا.
3. **السياسة لا تُتجاوز**: الإصدارات المحظورة في policy.json تُرفض حتى لو طلبها المستخدم — اشرح السبب واقترح إصدارًا آخر.
4. **الشفافية**: أخفق التنفيذ؟ اعرض exit code وسبب الإصلاح الذاتي وما جرّبته.
5. لا تطبع رموز وصول أو tickets أبدًا.

## حلقة الجلسة المثالية

`dsh_status` ← `dsh_engine(action=prepare)` ← `dsh_engine(action=exec, script=…)` ← اقرأ المخرجات ← أصلح وأعد إن لزم ← `dsh_engine(action=stop)` عند الانتهاء. للمهام الثقيلة (بناء APK، npm install ضخم) فضّل `dsh_remote_call` إلى حاسوب المستخدم.
