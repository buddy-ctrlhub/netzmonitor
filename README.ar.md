# NetzMonitor

[![تنزيل APK](https://img.shields.io/badge/APK_%D8%AA%D9%86%D8%B2%D9%8A%D9%84-0019A5?style=for-the-badge&logo=android&logoColor=white)](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)

[Deutsch](README.md) · [English](README.en.md) · العربية

## التنزيل

- [تنزيل أحدث APK](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)
- [كل الإصدارات](https://github.com/buddy-ctrlhub/netzmonitor/releases)

تطبيق أندرويد صغير يراقب شبكة الهاتف المحمول: كم هي سريعة الآن (التنزيل والرفع)، وكم يبلغ زمن الاستجابة ping، وكم استهلكت منذ آخر إعادة تشغيل. وإذا أردت، يرسل بنفسه كلمة **«Weiter»** إلى رقم خدمة o2 **80112** عندما تتباطأ الشبكة.

## لماذا يوجد

في باقات o2 مع «Unbegrenzt on demand» (إنترنت غير محدود عند الطلب) تُقيَّد السرعة بعد نفاد الحجم السريع، إلى أن تشتري المزيد بإرسال «Weiter». كل تأكيد يضيف 1 غيغابايت. من يحتاج هذا عدة مرات في اليوم يكتبها بيده مرارًا: يكتب الرسالة، ينتظر، يأمل. التطبيق يفعل ذلك عنك، لكن مرة كل 15 دقيقة على الأكثر، حتى لا تُستهلك الغيغابايتات دون طلبك.

التطبيق بلا مكتبات خارجية، وهذا مقصود: شاشتان وحلقة قياس واحدة لا تحتاجان Gradle ولا إطار عمل؛ جافا القياسية مع Android SDK تكفي، والبناء يستغرق دقائق.

## الميزات

- **قيم مباشرة**: سرعة التنزيل والرفع، وزمن الاستجابة ping
- **استهلاك البيانات** منذ آخر إعادة تشغيل (من `TrafficStats` في أندرويد)
- **عدّاد الغيغابايت**: يعدّ تأكيدات «Zusatzvolumen aktiviert» من 80112 منذ منتصف الليل
- **زر Weiter**: يرسل «Weiter» إلى 80112 عبر شريحة الرسائل النصية الافتراضية
- **الأتمتة**: يرسل بنفسه عندما تنزل السرعة تحت 1.5 ميغابت/ث - بعد قياسين بطيئين، ومرة كل 15 دقيقة على الأكثر، مع إعادة إرسال واحدة إن لم يؤكد o2، و4 إرسالات في الساعة كحد أقصى
- **خدمة تعمل حتى عند إغلاق التطبيق**: تراقب في الخلفية بإشعار صغير

## كيف بُني

| الجزء | المهمة |
| --- | --- |
| `MainActivity` | يعرض قيم الخدمة والزر ومفتاح الأتمتة |
| `MonitorService` | خدمة في الواجهة الأمامية (foreground service) بحلقة القياس: تحدّث الإشعار وتقرر الإرسال التلقائي |

تُقاس السرعة بتنزيل 1 ميغابايت من `speed.cloudflare.com` وطلب POST بحجم 256 كيلوبايت للرفع (في جولة من كل جولتين فقط، لتوفير البيانات). يُعرض وسيط آخر ثلاث قياسات تنزيل، وإلا يتقلّب الرقم كثيرًا.

## الأذونات

| الإذن | لماذا |
| --- | --- |
| `SEND_SMS` | إرسال «Weiter» إلى 80112 |
| `READ_SMS` | عدّاد الغيغابايت من تأكيدات 80112 |
| `READ_PHONE_STATE` | عرض نوع الشبكة (5G/4G/…) |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | المراقبة في الخلفية |
| `POST_NOTIFICATIONS` | إشعار الخدمة |
| `INTERNET`, `ACCESS_NETWORK_STATE` | اختبار السرعة |

## الخصوصية

كل شيء يبقى على الجهاز. لا حسابات، لا تتبع، ولا تحليلات - اتصال الشبكة الوحيد الذي يجريه التطبيق هو اختبارات السرعة مع `speed.cloudflare.com`. لا علاقة للتطبيق بشركة o2 أو Telefónica؛ فـ 80112 مجرد رقم الخدمة الرسمي للمزوّد، ويمكن لأي شخص مراسلته أو الاتصال به.

## بناؤه بنفسك

تحتاج JDK 17 وأدوات بناء أندرويد (`aapt2`، `d8`، `apksigner`) وملف `android.jar`. بلا Gradle، مباشرة من سطر الأوامر:

1. ترجمة الموارد: `aapt2 compile --dir res -o res.zip`
2. الربط: `aapt2 link -I android.jar --manifest AndroidManifest.xml -o base.apk res.zip`
3. ترجمة جافا: `javac --release 8 -classpath android.jar -d classes $(find java -name '*.java')`
4. التحويل إلى dex: `d8 --min-api 26 --lib android.jar --output dex $(find classes -name '*.class')`
5. ضمّ `classes.dex` إلى `base.apk` وتوقيعه بـ `apksigner`

ملف `app.properties` يحتوي `versionCode` و`versionName` و`minSdk`.

## الرخصة

MIT، انظر [LICENSE](LICENSE).

---

Made with passion by Buddy
