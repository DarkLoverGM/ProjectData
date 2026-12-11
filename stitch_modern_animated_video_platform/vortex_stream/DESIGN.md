---
name: Vortex Stream
colors:
  surface: '#121318'
  surface-dim: '#121318'
  surface-bright: '#38393f'
  surface-container-lowest: '#0d0e13'
  surface-container-low: '#1a1b21'
  surface-container: '#1e1f25'
  surface-container-high: '#292a2f'
  surface-container-highest: '#34343a'
  on-surface: '#e3e1e9'
  on-surface-variant: '#cbc3d7'
  inverse-surface: '#e3e1e9'
  inverse-on-surface: '#2f3036'
  outline: '#958ea0'
  outline-variant: '#494454'
  surface-tint: '#d0bcff'
  primary: '#d0bcff'
  on-primary: '#3c0091'
  primary-container: '#a078ff'
  on-primary-container: '#340080'
  inverse-primary: '#6d3bd7'
  secondary: '#4cd7f6'
  on-secondary: '#003640'
  secondary-container: '#03b5d3'
  on-secondary-container: '#00424e'
  tertiary: '#ffb2b7'
  on-tertiary: '#67001b'
  tertiary-container: '#ff516a'
  on-tertiary-container: '#5b0017'
  error: '#ffb4ab'
  on-error: '#690005'
  error-container: '#93000a'
  on-error-container: '#ffdad6'
  primary-fixed: '#e9ddff'
  primary-fixed-dim: '#d0bcff'
  on-primary-fixed: '#23005c'
  on-primary-fixed-variant: '#5516be'
  secondary-fixed: '#acedff'
  secondary-fixed-dim: '#4cd7f6'
  on-secondary-fixed: '#001f26'
  on-secondary-fixed-variant: '#004e5c'
  tertiary-fixed: '#ffdadb'
  tertiary-fixed-dim: '#ffb2b7'
  on-tertiary-fixed: '#40000d'
  on-tertiary-fixed-variant: '#92002a'
  background: '#121318'
  on-background: '#e3e1e9'
  surface-variant: '#34343a'
typography:
  display-hero:
    fontFamily: Plus Jakarta Sans
    fontSize: 56px
    fontWeight: '800'
    lineHeight: 64px
    letterSpacing: -0.03em
  display-hero-mobile:
    fontFamily: Plus Jakarta Sans
    fontSize: 36px
    fontWeight: '800'
    lineHeight: 44px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 32px
    fontWeight: '700'
    lineHeight: 40px
    letterSpacing: -0.02em
  headline-lg-mobile:
    fontFamily: Plus Jakarta Sans
    fontSize: 26px
    fontWeight: '700'
    lineHeight: 32px
    letterSpacing: -0.015em
  headline-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 24px
    fontWeight: '700'
    lineHeight: 30px
    letterSpacing: -0.01em
  headline-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 20px
    fontWeight: '600'
    lineHeight: 26px
  body-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
  body-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  body-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 18px
  label-mono-md:
    fontFamily: JetBrains Mono
    fontSize: 13px
    fontWeight: '500'
    lineHeight: 16px
    letterSpacing: 0.02em
  label-mono-sm:
    fontFamily: JetBrains Mono
    fontSize: 11px
    fontWeight: '500'
    lineHeight: 14px
    letterSpacing: 0.05em
  badge-caps:
    fontFamily: Plus Jakarta Sans
    fontSize: 10px
    fontWeight: '800'
    lineHeight: 12px
    letterSpacing: 0.08em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1.5rem
  gutter-mobile: 1rem
  margin: 2rem
  margin-mobile: 1rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.5rem
  space-xl: 2.5rem
---

## Brand & Style

This design system crafts an immersive, high-fidelity universe tailored for next-generation video streaming, live broadcasting, and creative media sharing. Tailored for digital-native creators, esports enthusiasts, and cinephiles, the interface prioritizes visual spectacle without sacrificing precision or performance. 

The aesthetic is built upon **Cinematic Dark Glassmorphism**: deep obsidian canvases paired with multi-layered frosted glass panels, ambient edge-glow backlights reactive to video thumbnails, and vibrant neon accents that illuminate on interaction. The atmosphere feels tactile, futuristic, and premium—evoking the sensation of sitting in an ultra-modern private screening studio operated by high-precision holographic controls.

Key brand traits:
- **Cinematic Immersion:** Content-first architecture where the UI yields gracefully to 4K video feeds, rich previews, and dynamic audio-visual states.
- **Electric Tactility:** Interactive touchpoints emit focused, diffused glows (cyan, electric violet, neon coral) to direct focus and celebrate engagement.
- **Precision Engineered:** Sharp geometric lines tempered by soft-radii frosted glass and ultra-legible technical micro-labels.

## Colors

The color architecture is built strictly on a deep obsidian foundation, allowing vivid neon accents to command visual hierarchy with cinematic energy.

### Core Hues
- **Obsidian Base (`#090A0F`):** The primary canvas background, absorbing visual distractions to anchor glowing elements.
- **Obsidian Elevated (`#12141F`):** Used for structural container backgrounds, sidebars, and base card surfaces.
- **Obsidian Highlight (`#1A1D2E`):** Surfaces, active states, and elevated modals requiring distinct separation from the canvas.
- **Electric Violet (`#8B5CF6`):** The signature primary hue. Applied to key actions (Phát ngay, Theo dõi), focal glow rings, and primary brand badges.
- **Vivid Cyan (`#06B6D4`):** Secondary accent reserved for live indicators (Trực tiếp), active telemetry, progress indicators, and interactive links.
- **Neon Coral (`#F43F5E`):** Tertiary spark utilized for breaking news, high-priority alerts, recording indicators (Đang ghi), and user-favorited states (Yêu thích).

### Surface Layers & Translucency
- **Glass Base:** `rgba(18, 20, 31, 0.70)` combined with `backdrop-filter: blur(16px)` and a hairline border of `rgba(255, 255, 255, 0.08)`.
- **Glass Hover / Active:** `rgba(26, 29, 46, 0.85)` with ambient light spill derived from the nearest video artwork or primary violet glow.
- **Text & Contrast:** Primary text is `#F8FAFC`, secondary technical metadata is `#94A3B8`, and disabled or muted states sit at `#475569`.

## Typography

Typography establishes an editorial hierarchy between human-friendly media titles and razor-sharp technical broadcast data. 

- **Primary & Display (Plus Jakarta Sans):** Employed across headlines, video titles, and navigational labels. Its geometric proportions bring modern poise, while tight negative tracking on display sizes conveys urgency and power. Vietnamese diacritics are balanced naturally without clipping line-height envelopes.
- **Monospaced Data & Accents (JetBrains Mono):** Dedicated to technical metadata: video durations (e.g., `12:48`), resolution tags (`4K UHD`, `HDR10+`), bitrate metrics, and timestamp counters. This introduces a studio-console flair to video controls and video cards.
- **Display Hero Scale:** Desktop headlines deploy bold weightings and negative letter-spacing for blockbuster presentations; mobile screens scale dynamically to ensure zero line overflow on Vietnamese compound terms (e.g., "Trải nghiệm Không gian Điện ảnh").

## Layout & Spacing

The layout embraces a responsive 12-column Bento fluid architecture designed to balance immersive 16:9 and 9:16 content blocks with high-density browsing grids.

- **Desktop (>= 1280px):** 12 columns with 24px (`1.5rem`) gutters and 32px (`2rem`) outer canvas padding. Navigation floats as a docked translucent bar at the top or a compact collapsible rail at the left. Bento grids utilize spans of 8+4 or 4+4+4 to juxtapose hero streams against live chat or trending playlists.
- **Tablet (768px – 1279px):** 8 columns with 20px gutters. Bento video modules collapse into 4+4 grids. Side-panels and chat modules slide into drawer overlays.
- **Mobile (< 768px):** 4 columns with 16px (`1rem`) gutters and 16px margins. Full bleed video views with a bottom floating glass bar for primary interactions (Khám phá, Xu hướng, Kênh đăng ký, Hồ sơ).
- **Rhythm Principle:** Content groupings rely on nested multi-level spaces: 4px–8px (`space-xs`–`space-sm`) between title and channel metadata; 16px (`space-md`) internal container padding; 40px (`space-xl`) separating thematic content swimlanes (e.g., "Phát trực tiếp hàng đầu", "Video đề xuất cho bạn").

## Elevation & Depth

Visual depth is achieved through **chromatic luminescence and frosted layering** rather than traditional black drop shadows.

- **Level 0 (Canvas):** Pure `#090A0F` base. Passive state.
- **Level 1 (Subsurface Containers):** `#12141F` with 60% opacity, 12px blur, and a delicate 1px perimeter border (`rgba(255, 255, 255, 0.05)`).
- **Level 2 (Floating Bento Cards & Modals):** Frosted glass (`rgba(26, 29, 46, 0.75)` with `backdrop-filter: blur(24px)`). Elevated by an ambient perimeter shadow: `0 8px 32px 0 rgba(0, 0, 0, 0.50)` complemented by a soft, hairline top highlight (`rgba(255, 255, 255, 0.12)`).
- **Level 3 (Reactive Glow & Focus Overlays):** Cards and active media players generate a backlighting halo using blurred pseudo-elements or dynamic canvas drop shadows: `0 0 40px rgba(139, 92, 246, 0.25)` or `0 0 35px rgba(6, 182, 212, 0.20)`. This mimics real-time display edge illumination (Ambilight).

## Shapes

The design uses a refined **0.5rem (8px)** base corner radius, scaling up to **1rem (16px)** for video cards and floating panels, creating a cohesive, modern visual cadence.

- **Micro Controls & Badges (8px / `rounded`):** Checkboxes, tags, dropdown triggers, and timecode chips maintain crisp 8px corners to preserve geometric clarity.
- **Video Bento Cards & Flyouts (16px / `rounded-lg`):** Video containers, player theater interfaces, and side drawers feature 16px radii. This softens the cinematic feed and cradles high-density previews elegantly.
- **Interactive Pills & Navigation (Full Capsule / 9999px):** Floating search bars, filter chips, call-to-action buttons, and floating navigation bars adopt full pill shapes, providing an organic counterweight to 16:9 rectangular media.

## Components

### 1. Translucent Floating Navigation Bar (Thanh Điều Hướng Nổi)
- **Structure:** Positioned fixed at viewport top, floating with 16px offset, full pill or `rounded-xl` shape.
- **Material:** Ultra-frosted glass (`rgba(18, 20, 31, 0.65)`, `backdrop-filter: blur(20px)`), framed with a 1px border `rgba(255, 255, 255, 0.08)`.
- **Items:** Brand logo with glowing mark, central search input with shortcut hint (`Ctrl + K`), and right-side interactive pill buttons ("Tải lên", avatar dropdown, chuông thông báo).

### 2. Interactive Bento Video Cards (Thẻ Video Bento Tương Tác)
- **Structure:** 16:9 aspect ratio media container over a sleek glass metadata shelf.
- **Thumbnails:** Hover triggers an instant 3-second silent auto-preview clip with a smooth 1.02x scale. A reactive backlight matching the average hue of the thumbnail diffuses underneath.
- **Badges:** Top-left live indicators ("TRỰC TIẾP") in Neon Coral with pulsing dot; bottom-right duration badge in monospaced font ("14:25", `JetBrains Mono`) with `rgba(0, 0, 0, 0.75)` backdrop blur.
- **Meta Block:** Channel avatar (40px circle with violet status ring), bold title (2 lines max), channel name with cyan verified checkmark, and view/time counters ("240K lượt xem • 2 giờ trước").

### 3. Floating Theater Video Player Controls (Thanh Điều Khiển Trình Phát)
- **Appearance:** Detached glass pill floating 24px above the bottom of the video frame.
- **Scrubber:** 4px ultra-slim progress line with Cyan (`#06B6D4`) buffer cache and Electric Violet (`#8B5CF6`) played fill. Hovering expands the bar to 8px and reveals a floating frame preview.
- **Buttons:** Minimalist iconography (Play/Pause, Âm lượng, 1080p60/4K switch, Phụ đề, Toàn màn hình) with micro-glows on hover.

### 4. Fluid Filter Chips & Pills (Thẻ Lọc Nội Dung)
- **Idle:** Frosted dark pill, text `#94A3B8`, border `rgba(255, 255, 255, 0.06)`.
- **Selected:** High-voltage state filled with linear gradient (Electric Violet to Vivid Cyan), crisp white text, and a `0 0 16px rgba(139, 92, 246, 0.4)` perimeter halo.
- **Labels:** E.g., "Tất cả", "Trò chơi", "Âm nhạc điện tử", "Công nghệ AI", "Phim ngắn 4K".

### 5. Glowing Upload Dropzone & Modals (Khu Vực Tải Lên & Cửa Sổ Nổi)
- **Dropzone:** Dashed neon gradient border (Electric Violet transitioning into Vivid Cyan), centered animated upload icon, reactive pulsing glow when dragging files ("Kéo thả video vào đây hoặc Duyệt tệp tin").
- **Specs Display:** Monospaced support pills below: `MP4, MOV, ProRes • Tối đa 50GB • 4K UHD 60fps`.
- **Modal Panels:** Backdrop obscured by deep obsidian dim (`rgba(9, 10, 15, 0.85)`), modal box framed in frosted glass with radiant corner accents.

### 6. Interactive Inputs, Checkboxes & Toggles (Thành Phần Biểu Mẫu)
- **Input Fields:** Dark glass base with subtle placeholder text. Focus triggers an electric cyan perimeter glow (`#06B6D4`) and brings typography into high contrast (`#F8FAFC`).
- **Switches & Radios:** Pill switches with glowing thumb sliders; toggling "Tự động phát" or "Chế độ Rạp chiếu" illuminates an interior violet gradient.