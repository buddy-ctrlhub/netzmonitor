# NetzMonitor

[![تنزيل APK](https://img.shields.io/badge/APK_%D8%AA%D9%86%D8%B2%D9%8A%D9%84-0019A5?style=for-the-badge&logo=android&logoColor=white)](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)

[Deutsch](README.md) · [English](README.en.md) · العربية

## التنزيل

- [تنزيل أحدث APK](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)
- [كل الإصدارات](https://github.com/buddy-ctrlhub/netzmonitor/releases)

تطبيق أندرويد صغير يراقب شبكة الهاتف المحمول: كم هي سريعة الآن (التنزيل والرفع)، وكم يبلغ زمن الاستجابة ping، وكم استهلكت منذ آخر إعادة تشغيل. وإذا أردت، يرسل بنفسه كلمة **«Weiter»** إلى رقم خدمة o2 **80112** عندما تتباطأ الشبكة.

## لماذا يوجد

في باقات o2 مع «Unbegrenzt on demand» (إنترنت غير محدود عند الطلب) تُقيَّد السرعة بعد نفاد الحجم السريع، إلى أن تشتري المزيد بإرسال «Weiter». كل تأكيد يضيف 1 غيغابايت. من يحتاج هذا عدة مرات في اليوم يكتبها بيده مرارًا: يكتب الرسالة، ينتظر، يأمل. التطبيق يفعل ذلك عنك: يفحص كل 15 ثانية كم استُهلك من كتلة 1 غيغابايت الجارية، ويرسل «Weiter» فور استهلاك 789 ميغابايت.

التطبيق بلا مكتبات خارجية، وهذا مقصود: شاشتان وحلقة قياس واحدة لا تحتاجان Gradle ولا إطار عمل؛ جافا القياسية مع Android SDK تكفي، والبناء يستغرق دقائق.

## الميزات

- **قيم مباشرة**: سرعة التنزيل والرفع، وزمن الاستجابة ping
- **استهلاك البيانات** منذ آخر إعادة تشغيل (من `TrafficStats` في أندرويد)
- **عدّاد الغيغابايت**: يعدّ تأكيدات «Zusatzvolumen aktiviert» من 80112 منذ منتصف الليل
- **زر Weiter**: يرسل «Weiter» إلى 80112 عبر شريحة الرسائل النصية الافتراضية
- **الأتمتة**: يرسل بنفسه فور استهلاك 789 ميغابايت من الكتلة الجارية - أو عندما تنزل السرعة تحت 1.5 ميغابت/ث (بعد قياسين بطيئين). وإن لم يؤكد o2 تُرسل إعادة واحدة؛ وبعد التأكيد تبدأ الكتلة التالية فورًا.
- **إشعارات 80112**: يزيل إشعارات رسائل 80112 تلقائيًا؛ والرسائل غير المعروفة من 80112 يبلّغ عنها التطبيق كتحذير
- **خدمة تعمل حتى عند إغلاق التطبيق**: تراقب في الخلفية بإشعار صغير

## كيف بُني

| الجزء | المهمة |
| --- | --- |
| `MainActivity` | يعرض قيم الخدمة والزر ومفتاح الأتمتة |
| `MonitorService` | خدمة في الواجهة الأمامية (foreground service) بحلقة القياس: تفحص استهلاك الكتلة كل 15 ثانية، وتقيس السرعة بانتظام وتقرر الإرسال التلقائي |
| `SmsNotifyListener` | يزيل إشعارات رسائل 80112 من شريط الحالة ويحذّر من رسائل 80112 غير المعروفة |

تُقاس السرعة بتنزيل 400 كيلوبايت من `speed.cloudflare.com` وطلب POST بحجم 128 كيلوبايت للرفع (في جولة من كل أربع جولات فقط، لتوفير البيانات). يُعرض وسيط آخر ثلاث قياسات تنزيل، وإلا يتقلّب الرقم كثيرًا.

## الأذونات

| الإذن | لماذا |
| --- | --- |
| `SEND_SMS` | إرسال «Weiter» إلى 80112 |
| `READ_SMS` | عدّاد الغيغابايت من تأكيدات 80112 |
| `READ_PHONE_STATE` | عرض نوع الشبكة (5G/4G/…) |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | المراقبة في الخلفية |
| `POST_NOTIFICATIONS` | إشعار الخدمة |
| وصول الإشعارات | إزالة إشعارات 80112 والإبلاغ عن الرسائل غير المعروفة |
| `INTERNET`, `ACCESS_NETWORK_STATE` | اختبار السرعة |

## الخصوصية

كل شيء يبقى على الجهاز. لا حسابات، لا تتبع، ولا تحليلات - اتصالات الشبكة الوحيدة هي القياسات (`speed.cloudflare.com` وبينغ إلى `1.1.1.1`) وفحص الإصدار عند التشغيل (`raw.githubusercontent.com`). لا علاقة للتطبيق بشركة o2 أو Telefónica؛ فـ 80112 مجرد رقم الخدمة الرسمي للمزوّد، ويمكن لأي شخص مراسلته أو الاتصال به.

## بناؤه بنفسك

تحتاج JDK 17 وأدوات بناء أندرويد (`aapt2`، `d8`، `apksigner`) وملف `android.jar`. بلا Gradle، مباشرة من سطر الأوامر:

1. ترجمة الموارد: `aapt2 compile --dir res -o res.zip`
2. الربط (ينشئ `gen/R.java` للخطوة 3): `aapt2 link -I android.jar --manifest AndroidManifest.xml --java gen -o base.apk --min-sdk-version 26 --target-sdk-version 36 --version-code 25 --version-name 3.4 res.zip`
3. ترجمة جافا: `javac --release 8 -classpath android.jar -d classes $(find java gen -name '*.java')`
4. التحويل إلى dex: `d8 --min-api 26 --lib android.jar --output dex $(find classes -name '*.class')`
5. ضمّ `classes.dex` إلى `base.apk` وتوقيعه بـ `apksigner`

ملف `app.properties` يحتوي `versionCode` و`versionName` و`minSdk` – تُمرَّر كأعلام في الخطوة 2.

## الرخصة

MIT، انظر [LICENSE](LICENSE).

---

Made with passion by Buddy
