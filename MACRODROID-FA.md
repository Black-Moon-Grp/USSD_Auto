# راهنمای MacroDroid برای USSD چندمرحله‌ای

هدف: با یک میان‌بر، کد `*800#` شماره‌گیری شود، بعد از آمدن منوی اپراتور عدد `1` در کادر نوشته شود و دکمه Send زده شود. ارسال مستقیم `*800*1#` روی شبکه شما خطا می‌دهد؛ باید همان مسیر منو طی شود.

نام دکمه‌ها و اکشن‌ها در خود MacroDroid به **انگلیسی** است (حتی اگر زبان گوشی فارسی باشد). در این راهنما همان نام انگلیسی آمده است.

## پیش‌نیازها (یک‌بار)

1. MacroDroid را از Google Play نصب کنید: https://play.google.com/store/apps/details?id=com.arlosoft.macrodroid
2. **سرویس دسترس‌پذیری MacroDroid را روشن کنید.** بدون این، اکشن UI Interaction کار نمی‌کند.
   - تنظیمات اندروید → Accessibility / دسترس‌پذیری → Installed apps / برنامه‌های نصب‌شده → **MacroDroid** (گاهی با برچسب UI interaction) را روشن کنید.
   - **سامسونگ (One UI):** Settings → Accessibility → Installed apps → MacroDroid.
   - **شیائومی (MIUI / HyperOS):** Settings → Additional settings → Accessibility → Downloaded apps → MacroDroid. بعد در Settings → Apps → Manage apps → MacroDroid این‌ها را هم بدهید: Autostart روشن، Battery saver روی **No restrictions**، و در صورت نیاز Display pop-up windows / Display over other apps.
3. وقتی MacroDroid اولین تماس را می‌سازد، مجوز **Phone** (و در صورت انتخاب سیم‌کارت، Phone state) را تأیید کنید.
4. صفحه باید **روشن** باشد. اکشن UI Interaction وقتی صفحه خاموش است اجرا نمی‌شود.

## ساخت ماکرو

در MacroDroid روی **Add Macro** بزنید. یک نام بگذارید؛ مثلاً `USSD 800-1`.

### Trigger (محرک)

روی **+** در بخش Triggers بزنید، دسته **Shortcuts** را باز کنید و یکی از این‌ها را انتخاب کنید:

- **Shortcut** — در فهرست به شکل **Shortcut Launched** دیده می‌شود. بعد از ذخیره ماکرو، MacroDroid می‌پرسد میان‌بر روی صفحه اصلی ساخته شود.
- **Floating Button** — یک دکمه شناور روی صفحه.
- **Widget Button** — ویجت MacroDroid روی هوم‌اسکرین (MacroDroid shortcut widget).

برای شروع، **Shortcut** ساده‌ترین است.

### Actions (اقدام‌ها)

این ترتیب را دقیقاً اضافه کنید.

#### ۱) شماره‌گیری `*800#`

دسته **Phone** → اکشن **Make Call**.

- گزینه **[Select Number]** را بزنید و همین را وارد کنید: `*800#`
- کاراکترهای `*` و `#` را MacroDroid خودش به‌درستی کد می‌کند؛ لازم نیست `%23` تایپ کنید. در اندروید ۱۴ به بالا MacroDroid کدهای USSD را در صورت نیاز داخل گیومه می‌پیچد تا درست شماره‌گیری شوند.
- اگر گوشی **دو سیم‌کارته** است (اندروید ۶ به بالا)، گزینه **Sim card** را باز کنید و سیم مورد نظر را انتخاب کنید. این گزینه مجوز Phone state می‌خواهد.
- Make Call تماس را همان لحظه می‌گیرد؛ فقط شماره را در شماره‌گیر پر نمی‌کند.

اگر بعد از اجرا فقط صفحه شماره‌گیر باز شد و کد ارسال نشد، یک اکشن UI Interaction برای کلیک روی دکمه **Call** / **تماس** هم بعد از یک Wait کوتاه اضافه کنید.

#### ۲) صبر تا دیالوگ منو بیاید (روش پیشنهادی)

بهترین حالت این است که منتظر ظاهر شدن متن منو بمانید، نه فقط یک تأخیر ثابت.

اکشن **Wait Until Trigger** را اضافه کنید:

- با دکمه **+** داخل همین اکشن، تریگر **Screen Contents** (گاهی **Screen Content**) را بگذارید.
- یک کلمه یا جمله ثابت از منوی اپراتور را وارد کنید (هر متنی که بعد از `*800#` روی دیالوگ می‌آید). اگر آن متن را هنوز نمی‌دانید، یک‌بار خودتان `*800#` را بگیرید و همان متن را کپی کنید.
- اگر گزینه **Include screen overlays** را دیدید، روشن کنید. دیالوگ USSD معمولاً روی بقیه برنامه‌ها (overlay) است. این گزینه در نسخه‌های جدید MacroDroid برای Screen Contents / Check Text on Screen اضافه شده و در بعضی امکانات به نسخه Pro نیاز دارد.
- **Timeout** را روی **Continue after timeout** بگذارید، حدود **۸ ثانیه**. اگر منو نیامد، ماکرو متوقف نشود و به اقدام بعدی برود (شاید دیالوگ آمده ولی متن دقیق فرق داشته).
- اگر خواستید دقیق‌تر باشد: **Cancel after timeout** با ۸ تا ۱۲ ثانیه، تا روی دیالوگ خالی چیزی تایپ نشود.

##### روش ساده‌تر (اگر Wait Until Trigger را نخواستید)

اکشن **Wait Before Next Action** را بگذارید روی **۴ ثانیه** (در شبکه کند ۵ تا ۷ ثانیه). این روش شکننده‌تر است چون گاهی منو دیرتر می‌رسد.

#### ۳) فوکوس روی کادر ورودی

اکشن **UI Interaction**.

- حالت **Click** را انتخاب کنید.
- اگر کادر به‌محض باز شدن فوکوس دارد: هدف **Current focus**.
- مطمئن‌ترین روش بار اول: **Identify in app**. بعد از انتخاب این گزینه به صفحه هوم برگردید، خودتان `*800#` را بگیرید تا دیالوگ باز شود، نوار اعلان را پایین بکشید و روی اعلان MacroDroid بزنید، بعد روی **کادر ورود متن** بزنید تا MacroDroid همان عنصر را ذخیره کند.
- گزینه جایگزین: **Text content** اگر برچسب کنار کادر وجود دارد؛ یا **View id** بعد از اکشن **Read Screen Contents**.
- اگر گزینه **Include screen overlays** در UI Interaction هست (نسخه Pro)، برای دیالوگ USSD آن را روشن کنید.

#### ۴) نوشتن عدد `1`

باز هم اکشن **UI Interaction**، این بار حالت **Paste**.

- به‌جای clipboard، **custom text** را روی `1` بگذارید (متن جادویی / Magic text هم پشتیبانی می‌شود).
- اگر دیدی گزینه **set the text directly** (نوشتن مستقیم به‌جای Paste از کلیپ‌بورد) هست، همان را روشن کنید.
- گزینه **clear existing content** را هم اگر هست فعال کنید تا محتوای قبلی پاک شود.
- Paste فقط وقتی کار می‌کند که یک کادر متن فوکوس داشته باشد؛ برای همین مرحله ۳ لازم است.

اگر Paste روی گوشی‌تان عمل نکرد: اول اکشن **Set Clipboard** با متن `1`، بعد UI Interaction → **Paste**.

#### ۵) مکث خیلی کوتاه

**Wait Before Next Action** حدود **۰٫۳ تا ۰٫۵ ثانیه** تا متن در کادر بنشیند.

#### ۶) زدن دکمه Send / ارسال

اکشن **UI Interaction** → **Click** → هدف **Text content**.

- متن را `ارسال` یا `Send` بگذارید.
- حالت را **containing** بگذارید (نه exact match)، چون بعضی پوسته‌ها فاصله یا حروف بزرگ/کوچک اضافه دارند.
- Wildcardها `*` و `?` هم پشتیبانی می‌شوند.
- **Include screen overlays** را اگر هست روشن کنید.
- در **Click Result** می‌توانید نتیجه موفقیت را در یک متغیر بولی ذخیره کنید تا اگر دکمه پیدا نشد، با If دوباره تلاش کنید یا متن دکمه را عوض کنید.

اگر متن دکمه روی گوشی شما چیز دیگری است (مثلاً **OK**، **تأیید**، **تایید**)، همان را وارد کنید. برای پیدا کردن متن دقیق:

- یک‌بار منو را دستی باز کنید، یا
- اکشن **Read Screen Contents** / **Check Text on Screen** را موقتاً اضافه کنید و خروجی را در System Log ببینید، یا
- از **Identify in app** روی خود دکمه استفاده کنید.

اگر متن اصلاً پیدا نشد (بعضی ROMهای شیائومی/سامسونگ فقط آیکون دارند):

1. Settings → Developer options → **Pointer location** را روشن کنید، انگشت را روی دکمه Send بگذارید و مختصات X,Y را از نوار بالای صفحه بخوانید.
2. در UI Interaction هدف **X,Y location** را با همان پیکسل (از لبه چپ و بالا) پر کنید.

### ذخیره و میان‌بر

ماکرو را Save کنید و فعال (enabled) بگذارید. اگر Trigger از نوع Shortcut است، میان‌بر را روی صفحه اصلی قرار دهید. صفحه را روشن نگه دارید و میان‌بر را بزنید.

## زنجیره کردن مرحله‌های بیشتر (مثلاً ۱، بعد ۲)

برای هر پاسخ بعدی، همان بلوک را تکرار کنید:

1. **Wait Until Trigger** با **Screen Contents** (کلمه‌ای از منوی مرحله بعد) و Timeout حدود ۸ ثانیه — یا **Wait Before Next Action** ۴ ثانیه
2. **UI Interaction → Click** روی کادر ورودی (Current focus یا همان Identify in app)
3. **UI Interaction → Paste** با عدد بعدی (مثلاً `2`)
4. **Wait Before Next Action** ۰٫۳ ثانیه
5. **UI Interaction → Click** با Text content روی `ارسال` یا `Send`

در پایان، اگر می‌خواهید متن پاسخ نهایی را ببینید یا ذخیره کنید:

- اکشن **Read Screen Contents** (و در صورت وجود Include screen overlays)
- بعد **Display Notification** یا **Popup Message** با متن جادویی همان متغیر

با **If clause** و متغیر **Click Result** می‌توانید اگر Send پیدا نشد، متن جایگزین (`OK` / `تأیید`) را امتحان کنید. با یک **Loop** کوتاه و **Check Text on Screen** هم می‌توانید تا ظاهر شدن منو صبر کنید و با **Break from Loop** خارج شوید.

## نکات زمان‌بندی و سامسونگ / شیائومی

- تأخیر ۲ ثانیه معمولاً کم است. از ۴ ثانیه شروع کنید و اگر منو دیر می‌آید به ۶–۸ ثانیه برسید. Wait Until Trigger از تأخیر ثابت مطمئن‌تر است.
- دیالوگ USSD در One UI و MIUI اغلب overlay است؛ بدون جستجوی overlay، Text content ممکن است عنصر را نبیند.
- نام دکمه‌ها بین اپراتور و پوسته فرق می‌کند: `Send`، `ارسال`، `OK`، `تأیید`. همان متنی را بگذارید که روی گوشی خودتان می‌بینید.
- MacroDroid را از Battery optimization خارج کنید. در شیائومی علاوه بر آن Autostart را روشن کنید وگرنه بعد از بسته شدن برنامه ماکرو از کار می‌افتد.
- UI Interaction با صفحه خاموش کار نمی‌کند؛ اگر لازم شد قبل از Make Call یک اکشن برای روشن ماندن صفحه بگذارید (مثلاً **Screen On** / Keep awake اگر در نسخه شما هست).
- ماکروهای UI Interaction شکننده‌اند؛ اگر اپراتور یا خود اندروید ظاهر دیالوگ را عوض کند، Identify in app را یک‌بار دیگر انجام دهید.

## خلاصه فهرست اکشن‌ها

Trigger: **Shortcut** (Shortcut Launched) — یا **Floating Button** / **Widget Button**

1. **Make Call** → [Select Number] = `*800#` + انتخاب **Sim card**
2. **Wait Until Trigger** → **Screen Contents** (overlay روشن، Timeout ۸ ثانیه)  *یا*  **Wait Before Next Action** ۴ ثانیه
3. **UI Interaction** → Click → Current focus / Identify in app (کادر متن)
4. **UI Interaction** → Paste → متن `1` (set directly + clear existing اگر موجود بود)
5. **Wait Before Next Action** ۰٫۳ ثانیه
6. **UI Interaction** → Click → Text content = `ارسال` یا `Send` (containing، overlay روشن)

بعد همین الگو را برای مرحله‌های بعدی تکرار کنید.
