# Vesper brand assets

The app icon and the Android TV banner are drawn from code, so they can be changed and exported again without a design tool.

| File | What it is |
| --- | --- |
| `vesper-mark.svg` | The evening-star mark as a vector: four points with the vertical ones a little longer, each side curving in towards the centre. |
| `render-assets.swift` | Draws `launcher/res/drawable-xxhdpi/icon.png` (144 × 144) and `banner.png` (480 × 270, the TV launcher's 160 × 90 dp banner) with the Manrope font the app bundles (`launcher/assets/manrope.ttf`, weight 500 for the wordmark). |
| `social-preview.png` | GitHub's link preview (1280 × 640): a picture of Home with the name on it. It isn't drawn by the script. Upload it under the repository's **Settings → General → Social preview**. |

## Export

On a Mac with the Xcode command line tools, from the repository root:

```bash
swift branding/render-assets.swift
```

To also get a check sheet (the icon in a circle and a rounded square, and the banner at full, half and launcher size), set `CHECK_OUT`:

```bash
CHECK_OUT=/tmp/vesper-check.png swift branding/render-assets.swift
```

## Colours

| Name | Hex | Used for |
| --- | --- | --- |
| Midnight | `#171D33` → `#0C1020` | Icon background (banner: `#11172A` → `#0A0F1D`) |
| Warm white | `#F8EDDC` | The star on the icon, the wordmark |
| Amber | `#E8B47B` | The star on the banner, the halo round the star |
| Evening glow | `#A56B3C` / `#B77A42` | The light rising from below |
| Horizon line | `#D5AB77` | The thin arc along the banner's bottom |

Inside the app the mark is `Icon.VESPER_STAR`, drawn with the same geometry in the theme's accent colour. The app's themes and each profile's colour are not brand colours: Settings and profiles keep following them.
