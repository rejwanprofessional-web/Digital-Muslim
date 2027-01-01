# Android Home Screen Widget Compatibility Guide

All five prototypes in `/widget-prototypes/` are designed specifically for **native Android Home Screen Widgets** (`AppWidgetProvider` + `RemoteViews`), NOT ordinary Jetpack Compose in-app screens.

## Supported Size Matrix

| Size Tier | Target Cells | Typical Bounds (`dp`) | Preview Footprint | Notes |
| --- | --- | --- | --- | --- |
| **Small** | `2×2` | `110–180 × 110–180` | `190×190 px` | Minimal text, primary ring/gauge or compact vertical rail |
| **Medium** | `4×2` | `250–340 × 110–160` | `360×180 px` | Default launcher placement for most devices |
| **Large** | `4×4` | `250–360 × 240–340` | `360×344 px` | Full schedule, concentric rings, daylight wave + Hijri grid |
| **Wide** | `5×2` | `340–440 × 110–160` | `460×176 px` | Tablet / wide phone horizontal asymmetric silhouettes |

## Native Production Technology Mapping

| Web Prototype Element | Native Android AppWidget Implementation |
| --- | --- |
| Glowing Circular Rings & Ticks | Pure `android.graphics.Canvas` → `Bitmap` (`ARGB_8888`, capped `≤ 360px` to stay far under Binder's ~1 MB transaction limit) |
| Keyhole / Raised-Ring Asymmetric Silhouettes (from sketch) | Transparent-background `FrameLayout` / `RelativeLayout` + 9-patch / vector drawable pill overlapping a `1:1` `ImageView` ring |
| Live Clock | Native Android `<TextClock>` (updates independently every minute without waking the app process) |
| Smooth Daylight Wave & Duration Bars | `Canvas`-rendered `Bitmap` (`Path` + `LinearGradient` fill) inside an `ImageView` |
| Hijri Calendar Mini-Grid | `Canvas`-rendered `Bitmap` OR compact `LinearLayout` rows (avoids nested `GridView` / `RemoteViewsService` overhead) |
| Countdown & Transitions | `AlarmManager` (`setExactAndAllowWhileIdle` when permitted, `setAndAllowWhileIdle` fallback) + cached-first `onReceive()` before any network I/O |
| Animations | Android `RemoteViews` do **not** run continuous 60fps CSS/Compose animations; production widgets update cleanly on minute boundaries, state transitions, and user interaction (tapping opens app). Optional `AnimatedVectorDrawable` is limited on third-party launchers. |

## Important Constraints
- Avoid `setTextViewTextSize` and custom `LayoutParamAction` calls that break on some Android 14/15 third-party launchers.
- Always render cached/offline `RemoteViews` and re-arm the tick alarm **before** performing any HTTP weather or Geocoder lookup.
- Maintain strict separation between the **5 obligatory prayers** (`Fajr`, `Dhuhr`, `Asr`, `Maghrib`, `Isha`) and **Sunrise**, **Ishraq**, **Duha**, and **Zawal**.
