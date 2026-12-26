# خطة الميغا أوفرهول الشاملة لتطبيق أثر (Athar Studio — Mega Overhaul Plan)

> **تاريخ الفحص:** 2026-12-26 | **الإصدار المفحوص:** `v6.0.2` (Build `74`)
> **نطاق الفحص:** محرك الرسم والمعالجة (`core/`, `ui/components/`, `ui/canvas/`)، الحفظ والأمان وإدارة الحالة (`project/`, `ui/viewmodel/`, `AtharStudioViewModel.kt`)، التصدير والخطوط والقص (`export/`, `typography/`, `ui/dialogs/`).

---

## ملخص تنفيذي للأعطال حسب الخطورة

| الخطورة | العدد | أبرز الأمثلة |
| --- | :---: | --- |
| **حرجة (Critical)** | 3 | اختفاء الصورة عند فتحها بدون مؤثرات، `recycle()` فوري للـ Bitmaps المستخدمة على RenderThread، ضياع صور طبقات الشعار/الملصق (`imageOverlayUri`) عند حفظ/فتح `.athar` |
| **عالية (High)** | 6 | عدم تطابق المعاينة مع التصدير (Pre-crop vs Post-crop)، تعذّر تحديد طبقات الصور باللمس، فواصل أفقية كل 64 صفاً في `AtharDetailEnhancerEngine`، حذف صور الـ overlay عند تنظيف الكاش، غياب تحقق `file://` عن `imageOverlayUri` في الاستعادة، إهمال `imageOverlayUri` في `SVG` و`replaceUriAcrossHistory` |
| **متوسطة (Medium)** | 6 | اختلاف ترتيب مراحل `DetailEnhancer` بين الكولاج والصورة الفردية، اختلاف قياس الـ Blur والـ Grain بين المعاينة والتصدير، تذبذب دقة المعاينة (540px→140ms×4)، انهيار `coerceIn(1, 0)` في `AtharGlitchEngine` للصور الضيقة، حالة mutable غير متزامنة في `CanvasBackgroundRenderer`، `hasVisibleOverlay` لا يحسب `isImageOverlay` |
| **منخفضة (Low)** | 4 | رسالة «انقر مرتين لإضافة نص» فوق تصاميم الصور فقط، كاش `overlayBitmapCache` ثابت بدقة 1024px، غياب فحص `isRecycled` في `AtharPaletteExtractor`، تباين مسار الزاوية في `AtharFlutedGlassEngine.applyFlutedGlassToBuffer` |

---

## المرحلة 1: إصلاحات حرجة فورية (P0 — Critical Fixes)

### 1.1 اختفاء الصورة عند فتحها في البداية بدون مؤثرات ثقيلة `[تم الإصلاح الآن]`
- **الملف:** `ui/components/CanvasBitmapState.kt:112-207`
- **السبب الجذري:** أُدخل انحدار في `v5.2.0-LTS` عند إضافة ذاكرة التخزين المؤقت ذات المراحل الأربع. عندما يكون `singleNeedsHeavy == false` (صورة عادية أو بلور فقط أو `ColorMix` فقط أو تعديلات `ColorMatrix` فقط)، كانت المراحل `singleStageGeo` و`singleStageColor` و`singleStageTexture` تُصفَّر إلى `null`. وفي المرحلة الأخيرة كان يتم فحص `val base = singleStageTexture; if (base == null) processedBgBitmap = null` **قبل** شرط `if (!singleNeedsHeavy)`. النتيجة: `processedBgBitmap = null` دائماً وترسم الشاشة خلفية سوداء صماء في `CanvasBackgroundRenderer.kt:143-145`.
- **الحل المنفَّذ:** تمرير `singleStageMix` كمفتاح واعتماد `processedBgBitmap = singleStageMix` مباشرةً عندما يكون `!singleNeedsHeavy`.

### 1.2 كراش محتمل `Canvas: trying to use a recycled bitmap` على RenderThread
- **الملفات:**
  - `core/AtharPatternFactory.kt:211-225`
  - `core/AtharMaskRenderer.kt:38-48`
- **السبب الجذري:** استدعاء `oldTile.recycle()` و`oldValue.second.recycle()` فوراً أثناء تحريك أشرطة التمرير أو التصدير المتزامن بينما ما يزال `RenderThread` / `BitmapShader` يقرأ الصورة القديمة.
- **خطة الإصلاح:**
  1. إزالة الاستدعاء اليدوي لـ `recycle()` عن الـ Bitmaps المرجّعة من الكاش والمرتبطة بـ `Canvas` على API 26+ (ترك استعادة الذاكرة الأصلية لـ GC بأمان كما فعلنا في `CanvasBitmapState.kt`).
  2. أو استخدام `AtomicReference` مع قائمة انتظار تأجيل تحرير صغيرة في المسارات غير المرتبطة بـ UI.

### 1.3 فقدان صور طبقات الصور/الشعارات (`imageOverlayUri`) داخل مشاريع `.athar`
- **الملف:** `project/AtharProjectManager.kt:136, 200-238, 392-455, 459-504`
- **السبب الجذري:**
  - `saveProject` لا يجمع ولا يحفظ ملفات `layer.imageOverlayUri` داخل أرشيف `.athar`.
  - `loadProjectFromStream` و`sanitizeImportedCanvasJson` لا يستخرجان ولا يعيدان ربط `image_overlay_uri`.
  - `hasVisibleOverlay` (سطر 136) لا يتحقق من `it.isImageOverlay`.
- **خطة الإصلاح:**
  1. عند الحفظ: نسخ كل `imageOverlayUri` فريد إلى مسار `overlays/<index>` داخل `.athar` (بنفس فحوصات الحجم `copyStreamBounded`).
  2. عند التحميل: استخراج `overlays/[0-9]+` إلى `sessionDir` وإعادة ربط `image_overlay_uri` في `sanitizeImportedCanvasJson` وحذفها إن لم تكن موجودة في الأرشيف.
  3. تضمين `it.isImageOverlay` في `hasVisibleOverlay`.

---

## المرحلة 2: استكمال دعم طبقات الصور (`Image Overlay`) وسلامة البيانات والأمان (P1)

### 2.1 تعذّر تحديد طبقات الصور باللمس على اللوحة
- **الملف:** `ui/canvas/CanvasHitTester.kt:34`
- **المشكلة:** `if (!layer.shapeConfig.isShape && layer.displayText.isEmpty()) continue` تتجاهل `layer.isImageOverlay`.
- **الإصلاح:** إضافة `!layer.isImageOverlay` للشرط وحساب أبعاد الصورة من نسبة أبعادها الفعلية.

### 2.2 ثغرات أمان وحذف بيانات في `AtharSessionRecovery` و`StudioHistoryController`
- **الملفات:**
  - `project/AtharSessionRecovery.kt:72-95, 110-145`
  - `ui/viewmodel/StudioHistoryController.kt:163-189`
  - `ui/AtharStudioViewModel.kt:471-484, 709-725, 818-827`
  - `project/AtharMediaStaging.kt:38-42`
- **المشاكل:**
  1. `AtharSessionRecovery.loadDraft` لا يتحقق من أن `image_overlay_uri` من نوع `file://` ينتمي لمجلدات التطبيق الداخلية (`isInternalPersistentUri`) — ثغرة قراءة ملفات داخلية غير مصرح بها إذا عُدّل ملف الاستعادة.
  2. `AtharSessionRecovery.getReferencedAssetPaths` لا يدرج `image_overlay_uri`، مما يؤدي لحذف صور الـ overlay أثناء تنظيف الكاش الدوري (`pruneOldSessionMedia`).
  3. `StudioHistoryController.replaceUriAcrossHistory` يحدّث `backgroundImageUri` و`customMaskUri` و`collageState.cells`، لكنه **لا يحدّث `layer.imageOverlayUri`**.
  4. في `AtharStudioViewModel`، الدوال `setBackgroundImageUri` و`setCustomMaskUri` و`setCollageCellPhoto` و`fillCollageWithPhotos` لا تستدعي `history.replaceUriAcrossHistory` عند نقل الـ URI المؤقت إلى تخزين دائم (عكس `addImageOverlayLayer` التي تستدعيه!). التراجع (Undo) قد يعيد التطبيق إلى `content://` منتهي الصلاحية.
  5. `AtharMediaStaging.persistUriIfNeeded` يُرجع أي `file://` غير موثوق كما هو بدلاً من رفضه صراحةً.
- **الإصلاح:** توحيد التحقق من URI، إدراج `image_overlay_uri` في جميع المسارات، واستدعاء `replaceUriAcrossHistory` في كل مكان يتم فيه staging لصورة.

### 2.3 عدم تصدير طبقات الصور في SVG
- **الملف:** `export/AtharSvgExporter.kt` (حلقة الطبقات حول سطر 130)
- **المشكلة:** `generateSvgString` يتخطى طبقات `layer.isImageOverlay` لأن `displayText` فارغ.
- **الإصلاح:** إضافة فرع `if (layer.isImageOverlay)` يُدرج عنصر `<image>` مرمّز Base64 (مع `clipPath` عند وجود `imageOverlayCornerRadius` واحترام `textOpacity` و`blendMode` و`transform`).

---

## المرحلة 3: تطابق المعاينة مع التصدير وجودة المعالجة (P1 — Rendering Parity)

### 3.1 اختلاف الترتيب: المعاينة (Pre-crop) مقابل التصدير (Post-crop)
- **الملفات:** `ui/components/CanvasBitmapState.kt:72-207`, `ui/components/CanvasBackgroundRenderer.kt:125-142` مقابل `core/AtharBackgroundPipeline.kt:519-566`
- **المشكلة:** المعاينة تطبق Blur وColorMix وFlutedGlass وOpticalLens وDetailEnhancer وGrain وGlow وGlitch على كامل `rawBgBitmap` قبل القص والإطار (`populateMatrix`)، بينما التصدير يقص أولاً ثم يطبق المؤثرات. عند تحريك/تكبير الصورة أو اختلاف نسبة الأبعاد، تختلف نتيجة الزجاج المضلع والوهج والعدسة والـ Grain بوضوح.
- **الإصلاح:** توحيد مسار المعالجة ليطبق المؤثرات الهندسية والبصرية على الإطار المقصوص بنسبة أبعاد اللوحة (مع Proxy منخفض الدقة أثناء السحب).

### 3.2 تشوّه الحواف كل 64 صفاً في `AtharDetailEnhancerEngine`
- **الملف:** `core/AtharDetailEnhancerEngine.kt:32-56`
- **المشكلة:** عند `inPlace = true` (`source === target`)، كل شريحة (strip) تكتب نتيجتها المعدَّلة داخل `source` قبل أن تقرأ الشريحة التالية تداخل `radius` صفاً من الأعلى، مما يخلق فواصل أفقية مرئية كل 64 صفاً.
- **الإصلاح:** الاحتفاظ بـ Ring Buffer من `radius` صفاً أصلياً غير معدَّل قبل كتابة كل شريحة.

### 3.3 اختلاف ترتيب المراحل بين الكولاج والصورة الفردية
- **الملف:** `core/AtharBackgroundPipeline.kt:289-303` مقابل `core/AtharPipelineStages.kt:161-194`
- **المشكلة:** الصورة الفردية تطبق `CompositeColorFilter` قبل `DetailEnhancer`، بينما الكولاج يطبقه بعده.
- **الإصلاح:** توحيد الترتيب في دالة مشتركة (`CompositeColorFilter` ثم `DetailEnhancer`).

### 3.4 تباين مقياس Blur وGrain بين المعاينة والتصدير
- **الملفات:** `ui/components/CanvasBitmapState.kt:83,219,241-245`, `core/AtharBackgroundPipeline.kt:136-157,183`, `core/AtharFilmGrainEngine.kt:75`
- **الإصلاح:** توحيد `referenceWidthPx` وحساب نصف قطر الضبابية بالنسبة لحجم اللوحة الفعلي دون قص قسري لقيم `1..5` إلى `1` في المعاينة.

---

## المرحلة 4: الاستقرار، الأداء، وتحسينات التجربة (P2 — Stability & Polish)

### 4.1 القضاء على تذبذب الدقة المتسلسل في `CanvasBitmapState`
- **الملف:** `ui/components/CanvasBitmapState.kt:89-207`
- **المشكلة:** كل مرحلة تنتظر `140ms` مستقلة ثم تُرقّي الدقة إلى full-res، مما يعيد تشغيل كل المراحل اللاحقة بـ Proxy 540px من جديد (~560ms+ تذبذب).
- **الإصلاح:** تمرير هدف الدقة (Proxy vs Full) من منسّق واحد (debounce واحدة `140ms` للمسار الكامل بدلاً من 4 مؤقتات متداخلة).

### 4.2 انهيار `AtharGlitchEngine` مع الصور الضيقة جداً (`w <= 3`)
- **الملف:** `core/AtharGlitchEngine.kt:29,108`
- **المشكلة:** `coerceIn(1, w / 4)` ترمي `IllegalArgumentException` عند `w in 1..3`.
- **الإصلاح:** حماية مبكرة `if (w < 4 || h < 4) return` أو `maxSplit = (w / 4).coerceAtLeast(1)`.

### 4.3 حالة مشتركة غير متزامنة في `CanvasBackgroundRenderer` و`AtharMaskRenderer`
- **الملفات:** `ui/components/CanvasBackgroundRenderer.kt:20-50`, `core/AtharMaskRenderer.kt:30`
- **الإصلاح:** عزل `Matrix` و`Paint` لكل استدعاء/ThreadLocal أو حماية الوصول بـ `@Synchronized` عند وجود رسم متزامن.

### 4.4 تحسينات `CanvasView` و`CanvasLayerTextRenderer` و`AtharPaletteExtractor` و`AtharFlutedGlassEngine`
1. `ui/components/CanvasView.kt:289`: تضمين `it.isImageOverlay` حتى لا تظهر رسالة «انقر مرتين لإضافة نص» فوق تصاميم الصور.
2. `ui/canvas/CanvasLayerTextRenderer.kt:552-561`: رفع دقة فك تشفير `overlayBitmapCache` أثناء التصدير 2K/4K وإضافة `trimAll()` عند تحرير الذاكرة (`onTrimMemory`).
3. `core/AtharPaletteExtractor.kt:20-24`: التحقق من `!source.isRecycled && source.width > 0 && source.height > 0`.
4. `core/AtharFlutedGlassEngine.kt:242-288`: مواءمة دالة `applyFlutedGlassToBuffer` مع `processAngledStrips`.

### 4.5 تحسينات `AtharSvgExporter` للخطوط المخصصة والأحجام الكبيرة
- **الملف:** `export/AtharSvgExporter.kt:103, 224`
- **المشاكل:** تضمين خلفية PNG 1080×1920 كـ Base64 قد يولّد نص SVG ضخماً جداً (10–25MB)، وعدم تحويل النصوص ذات `textSpans` لخطوط مخصصة إلى مسارات.
- **الإصلاح:** استخدام جودة JPEG/WebP مضغوطة للخلفية النقطية غير الشفافة داخل SVG، وتوضيح خيار التضمين للمستخدم.

---

## المرحلة 5: بوابة الاختبارات والتحقق النهائي (QA Gate)

- [ ] إضافة اختبار انحدار في `test/` يغطي:
  1. `singleNeedsHeavy == false` يُرجع `raw/singleStageMix` غير فارغ في المعاينة.
  2. حفظ واستعادة `.athar` يحتوي على طبقة `imageOverlayUri`.
  3. `CanvasHitTester` يختار طبقات `isImageOverlay`.
  4. `AtharGlitchEngine` لا ينهار عند `w = 1..3`.
  5. `AtharDetailEnhancerEngine` مع `inPlace = true` يعطي نفس نتيجة `inPlace = false` بدون فواصل كل 64 صفاً.
  6. `AtharSessionRecovery` يرفض `file://` خارج المجلدات الداخلية ويحفظ `image_overlay_uri` من التنظيف.
- [ ] تشغيل `./gradlew testReleaseUnitTest` و`./gradlew lintRelease` و`./gradlew assembleDebug`.
