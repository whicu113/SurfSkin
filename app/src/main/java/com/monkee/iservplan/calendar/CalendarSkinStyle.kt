package com.monkee.iservplan.calendar

/**
 * Isolated stylesheet for Calendar 2.0. It is injected only via Constructable Stylesheets
 * (`document.adoptedStyleSheets`), never via <style> tags (strict CSP compatible) and every rule is
 * scoped to `#surfskin-calendar`, `html.surfskin-cal-active` or `html.surfskin-cal-form-page`.
 *
 * Palette values mirror `ui/theme/Color.kt`; `CalendarSkinPaletteTest` checks that both stay equal.
 */
object CalendarSkinStyle {

    /** Hex values (without #) keyed by CSS custom property name; verified against Color.kt. */
    val paletteHex: Map<String, String> = linkedMapOf(
        "--cal-bg" to "0E0F12",
        "--cal-ink" to "F2F2EE",
        "--cal-text-secondary" to "9BA0AA",
        "--cal-text-subtitle" to "C4C8D0",
        "--cal-rail" to "2C3038",
        "--cal-tab-bar" to "17191D",
        "--cal-border" to "262930",
        "--cal-day-inactive" to "22252C",
        "--cal-cancel-stripe-bg" to "1E2026",
        "--cal-cancel-stripe-fg" to "2D313B",
        "--cal-cancel-text" to "9BA0AA",
        "--cal-pause-border" to "4A4E58",
        "--cal-friend-lesson" to "D8DADF",
        "--cal-white" to "FFFFFF",
        "--cal-green" to "1FBF75",
        "--cal-orange" to "FF7A1A",
        "--cal-violet" to "6A47FF",
        "--cal-pink" to "FF4D8D",
        "--cal-blue" to "2D8CFF",
        "--cal-cyan" to "00B8D9",
        "--cal-lime" to "A3D900"
    )

    private val variableBlock: String = paletteHex.entries.joinToString("\n    ") { (name, hex) ->
        "$name: #$hex;"
    }

    val CSS: String = """
        /* ── SurfSkin Calendar 2.0: palette mirrored from ui/theme/Color.kt ── */
        html.surfskin-cal-active,
        html.surfskin-cal-form-page {
            ${variableBlock}
            --cal-surface: #17191D;
            --cal-surface-high: #22252C;
            --cal-danger: #F87171;
            --cal-radius-tile: 14px;
            --cal-radius-card: 18px;
            --cal-radius-sheet: 24px;
            --cal-radius-control: 12px;
            --cal-fast: 150ms;
            --cal-medium: 240ms;
            --cal-ease: cubic-bezier(0.2, 0, 0, 1);
            --cal-font-display: "Space Grotesk", "Inter", system-ui, -apple-system, "Segoe UI", sans-serif;
            --cal-font-body: "Inter", system-ui, -apple-system, "Segoe UI", sans-serif;
        }

        /* Hide only the native IServ calendar page while our isolated overlay is mounted. */
        html.surfskin-cal-active body {
            overflow: hidden !important;
            background: var(--cal-bg) !important;
        }
        html.surfskin-cal-active body > #wrapper,
        html.surfskin-cal-active #wrapper,
        html.surfskin-cal-active #sidebar-wrapper,
        html.surfskin-cal-active #page-content-wrapper,
        html.surfskin-cal-active .sidebar,
        html.surfskin-cal-active #topbar,
        html.surfskin-cal-active body > .modal,
        html.surfskin-cal-active body > .modal-backdrop,
        html.surfskin-cal-active .jconfirm {
            display: none !important;
        }

        /* ── Overlay root ── */
        #surfskin-calendar {
            position: fixed;
            inset: 0;
            z-index: 2147483000;
            display: flex;
            flex-direction: column;
            background: var(--cal-bg);
            color: var(--cal-ink);
            font-family: var(--cal-font-body);
            font-size: 15px;
            line-height: 1.4;
            -webkit-font-smoothing: antialiased;
            -webkit-tap-highlight-color: transparent;
            overflow: hidden;
        }
        #surfskin-calendar *,
        #surfskin-calendar *::before,
        #surfskin-calendar *::after {
            box-sizing: border-box;
        }
        /* Low-specificity reset: component classes below must win over this rule. */
        :where(#surfskin-calendar) button {
            font-family: inherit;
            color: inherit;
            border: 0;
            background: none;
            padding: 0;
            margin: 0;
            cursor: pointer;
            text-align: inherit;
            -webkit-appearance: none;
            appearance: none;
        }
        #surfskin-calendar button:focus-visible,
        #surfskin-calendar [role="button"]:focus-visible,
        #surfskin-calendar input:focus-visible,
        #surfskin-calendar select:focus-visible,
        #surfskin-calendar textarea:focus-visible {
            outline: 2px solid var(--cal-orange);
            outline-offset: 2px;
        }
        #surfskin-calendar .cal-sr-only {
            position: absolute;
            width: 1px;
            height: 1px;
            overflow: hidden;
            clip: rect(0 0 0 0);
            white-space: nowrap;
        }

        .cal-root-inner {
            display: flex;
            flex-direction: column;
            height: 100%;
            min-height: 0;
            position: relative;
        }
        #surfskin-calendar .cal-topbar {
            flex: 0 0 auto;
            padding: calc(12px + env(safe-area-inset-top, 0px)) 20px 10px;
            background: var(--cal-bg) !important;
            background-color: var(--cal-bg) !important;
            color: var(--cal-ink) !important;
            border-color: transparent !important;
            position: relative;
            z-index: 5;
        }
        .cal-brand-row {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 8px;
            min-height: 46px;
        }
        .cal-month-nav {
            display: flex;
            align-items: center;
            gap: 2px;
            flex: 1 1 auto;
            min-width: 0;
        }
        .cal-nav-btn {
            flex: 0 0 auto;
            width: 36px;
            height: 44px;
            border-radius: 12px;
            display: inline-flex;
            align-items: center;
            justify-content: center;
            color: var(--cal-text-secondary);
            font-size: 28px;
            line-height: 1;
        }
        .cal-nav-btn:active { background: var(--cal-surface-high); }
        .cal-period-label {
            display: flex;
            flex-direction: column;
            align-items: flex-start;
            padding: 4px 4px;
            flex: 1 1 auto;
            min-width: 0;
            overflow: hidden;
        }
        .cal-month-label {
            display: block;
            max-width: 100%;
            overflow: hidden;
            text-overflow: ellipsis;
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 23px;
            line-height: 1.05;
            letter-spacing: -0.02em;
            color: var(--cal-ink);
            white-space: nowrap;
        }
        .cal-year-label {
            font-size: 12px;
            font-weight: 600;
            letter-spacing: 0.08em;
            color: var(--cal-text-secondary);
            margin-top: 2px;
        }
        .cal-top-actions {
            display: flex;
            align-items: center;
            gap: 8px;
            flex: 0 0 auto;
        }
        .cal-today-btn {
            height: 38px;
            padding: 0 12px;
            border-radius: 999px !important;
            background: var(--cal-day-inactive);
            color: var(--cal-ink) !important;
            font-size: 13px;
            font-weight: 600;
            white-space: nowrap;
        }
        .cal-add-btn {
            height: 40px;
            padding: 0 20px !important;
            border-radius: 999px !important;
            background: var(--cal-orange) !important;
            background-color: var(--cal-orange) !important;
            color: #111111 !important;
            font-size: 13.5px;
            font-weight: 800;
            white-space: nowrap;
            box-shadow: 0 4px 14px rgba(255, 122, 26, 0.22);
        }
        .cal-add-btn:active { transform: scale(0.97); }
        .cal-view-switch {
            display: flex;
            gap: 4px;
            padding: 4px;
            margin-top: 10px;
            background: var(--cal-tab-bar);
            border: 1px solid var(--cal-border);
            border-radius: 999px;
            width: 100%;
        }
        .cal-view-btn {
            flex: 1 1 0;
            height: 34px;
            border-radius: 999px !important;
            color: var(--cal-text-secondary) !important;
            font-size: 13px;
            font-weight: 600;
            text-align: center !important;
            transition: background var(--cal-fast) var(--cal-ease), color var(--cal-fast) var(--cal-ease);
        }
        .cal-view-btn[aria-selected="true"] {
            background: var(--cal-ink) !important;
            background-color: var(--cal-ink) !important;
            color: #111111 !important;
            font-weight: 800;
        }
        .cal-refresh-bar {
            height: 2px;
            margin: 8px -20px -10px;
            overflow: hidden;
            background: transparent;
        }
        .cal-refresh-bar span {
            display: block;
            width: 40%;
            height: 100%;
            background: var(--cal-orange);
            border-radius: 2px;
            animation: cal-slide 1.1s var(--cal-ease) infinite;
        }

        .cal-scroll {
            flex: 1 1 auto;
            min-height: 0;
            overflow-y: auto;
            overflow-x: hidden;
            -webkit-overflow-scrolling: touch;
            overscroll-behavior: contain;
            padding: 0 20px calc(28px + env(safe-area-inset-bottom, 0px));
        }
        .cal-scroll.is-week { padding-left: 0; padding-right: 0; }
        .cal-scroll.is-month { padding-left: 14px; padding-right: 14px; }
        .cal-screen-reader-summary { margin-top: 6px; }

        /* ── Day view: date strip ── */
        .cal-day-strip-wrap {
            margin: 8px -20px 0;
            padding: 0 20px 2px;
        }
        .cal-day-strip {
            display: flex;
            gap: 6px;
            overflow-x: auto;
            padding: 6px 2px 8px;
            scrollbar-width: none;
            -webkit-overflow-scrolling: touch;
        }
        .cal-day-strip::-webkit-scrollbar { display: none; }
        .cal-day-tile {
            flex: 0 0 62px;
            height: 60px;
            border-radius: var(--cal-radius-tile) !important;
            background: var(--cal-day-inactive) !important;
            background-color: var(--cal-day-inactive) !important;
            border: 2px solid transparent !important;
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            gap: 1px;
            color: var(--cal-text-secondary) !important;
            transition: border-color var(--cal-fast) var(--cal-ease), background var(--cal-fast) var(--cal-ease);
        }
        .cal-day-tile.is-today { color: var(--cal-ink) !important; }
        .cal-day-tile.is-selected {
            background: var(--cal-day-inactive) !important;
            background-color: var(--cal-day-inactive) !important;
            border-color: var(--cal-white) !important;
            color: var(--cal-ink) !important;
        }
        .cal-tile-weekday {
            font-size: 11px;
            font-weight: 600;
            line-height: 1.1;
            color: var(--cal-text-secondary);
        }
        .cal-day-tile.is-selected .cal-tile-weekday { color: var(--cal-ink); }
        .cal-tile-num {
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 20px;
            line-height: 1.05;
            color: var(--cal-ink);
        }
        .cal-tile-bars {
            display: flex;
            gap: 3px;
            height: 3px;
            margin-top: 2px;
        }
        .cal-tile-bar {
            width: 8px;
            height: 3px;
            border-radius: 2px;
            background: var(--cal-rail);
        }
        .cal-tile-bar.cal-c-lime { background: var(--cal-lime); }
        .cal-tile-bar.cal-c-pink { background: var(--cal-pink); }
        .cal-tile-bar.cal-c-blue { background: var(--cal-blue); }
        .cal-tile-bar.cal-c-violet { background: var(--cal-violet); }
        .cal-tile-bar.cal-c-orange { background: var(--cal-orange); }
        .cal-tile-bar.cal-c-green { background: var(--cal-green); }
        .cal-tile-bar.cal-c-cyan { background: var(--cal-cyan); }

        /* ── Day view: heading ── */
        .cal-day-head { margin-top: 18px; }
        .cal-day-name {
            margin: 0;
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: clamp(36px, 11.5vw, 46px);
            line-height: 0.98;
            letter-spacing: -0.035em;
            color: var(--cal-ink);
            overflow-wrap: anywhere;
        }
        .cal-day-full-date {
            margin-top: 6px;
            font-size: 14px;
            font-weight: 500;
            color: var(--cal-text-secondary);
        }
        .cal-day-summary {
            margin-top: 8px;
            font-size: 15px;
            font-weight: 500;
            color: var(--cal-text-subtitle);
        }
        .cal-day-summary strong {
            color: var(--cal-ink);
            font-weight: 700;
        }

        /* ── All-day events ── */
        .cal-allday { margin-top: 24px; }
        .cal-section-label {
            font-size: 11px;
            font-weight: 700;
            letter-spacing: 0.09em;
            text-transform: uppercase;
            color: var(--cal-text-secondary);
            margin-bottom: 8px;
        }
        .cal-allday-list { display: flex; flex-direction: column; gap: 8px; }
        .cal-allday-card {
            width: 100%;
            display: flex;
            align-items: center;
            gap: 10px;
            padding: 12px 14px;
            border-radius: var(--cal-radius-card);
            background: var(--cal-day-inactive);
            border: 1.5px dashed var(--cal-pause-border);
            color: var(--cal-ink) !important;
        }
        .cal-allday-card .cal-allday-stripe {
            flex: 0 0 6px;
            align-self: stretch;
            border-radius: 6px;
            background: var(--cal-orange);
        }
        .cal-allday-card.cal-c-lime .cal-allday-stripe { background: var(--cal-lime); }
        .cal-allday-card.cal-c-pink .cal-allday-stripe { background: var(--cal-pink); }
        .cal-allday-card.cal-c-blue .cal-allday-stripe { background: var(--cal-blue); }
        .cal-allday-card.cal-c-violet .cal-allday-stripe { background: var(--cal-violet); }
        .cal-allday-card.cal-c-green .cal-allday-stripe { background: var(--cal-green); }
        .cal-allday-card.cal-c-cyan .cal-allday-stripe { background: var(--cal-cyan); }
        .cal-allday-main {
            flex: 1 1 auto;
            min-width: 0;
            display: flex;
            flex-direction: column;
            gap: 2px;
        }
        .cal-allday-title {
            display: block;
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 17px;
            line-height: 1.15;
            overflow-wrap: anywhere;
        }
        .cal-allday-meta {
            display: block;
            font-size: 12px;
            line-height: 1.3;
            color: var(--cal-text-secondary);
            overflow-wrap: anywhere;
        }
        .cal-allday-chip {
            margin-left: auto;
            flex: 0 0 auto;
            font-size: 10.5px;
            font-weight: 700;
            letter-spacing: 0.04em;
            text-transform: uppercase;
            padding: 4px 8px;
            border-radius: 999px;
            background: rgba(255, 255, 255, 0.08);
            color: var(--cal-text-subtitle);
        }

        /* ── Day view: timeline ── */
        .cal-timeline { margin-top: 26px; display: flex; flex-direction: column; gap: 10px; }
        .cal-timeline-head { margin-bottom: -4px; }
        .cal-tl-row {
            display: grid;
            grid-template-columns: 46px 16px minmax(0, 1fr);
            gap: 0 4px;
            align-items: stretch;
        }
        .cal-time-col {
            padding-top: 14px;
            display: flex;
            flex-direction: column;
            gap: 2px;
            color: var(--cal-text-secondary);
            font-variant-numeric: tabular-nums;
        }
        .cal-time-start {
            font-size: 13px;
            font-weight: 700;
            color: var(--cal-text-secondary);
        }
        .cal-time-end { font-size: 11px; color: var(--cal-text-secondary); opacity: 0.75; }
        .cal-rail-col { position: relative; }
        .cal-rail-col::before {
            content: "";
            position: absolute;
            top: 0;
            bottom: -10px;
            left: 50%;
            width: 2px;
            margin-left: -1px;
            background: var(--cal-rail);
        }
        .cal-tl-row:last-child .cal-rail-col::before { bottom: 18px; }
        .cal-rail-dot {
            position: absolute;
            top: 19px;
            left: 50%;
            width: 8px;
            height: 8px;
            margin-left: -4px;
            border-radius: 50%;
            background: var(--cal-text-secondary);
            box-shadow: 0 0 0 3px var(--cal-bg);
            z-index: 1;
        }
        .cal-gap-row {
            display: grid;
            grid-template-columns: 46px 16px minmax(0, 1fr);
            gap: 0 4px;
            min-height: 32px;
            max-height: 76px;
            align-items: center;
        }
        .cal-gap-time {
            font-size: 11px;
            color: var(--cal-text-secondary);
            opacity: 0.8;
            font-variant-numeric: tabular-nums;
        }
        .cal-gap-pill {
            grid-column: 3;
            border: 1px dashed var(--cal-pause-border);
            border-radius: 14px;
            padding: 6px 12px;
            font-size: 11.5px;
            font-weight: 600;
            letter-spacing: 0.03em;
            color: var(--cal-text-secondary);
            background: rgba(255, 255, 255, 0.015);
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
        }

        /* ── Event cards (bright subject surfaces, dark ink) ── */
        .cal-card {
            position: relative;
            display: flex;
            flex-direction: column;
            gap: 4px;
            width: 100%;
            min-height: 78px;
            padding: 13px 16px 12px;
            border-radius: var(--cal-radius-card);
            background: var(--cal-day-inactive);
            color: #111111 !important;
            text-align: left;
            overflow: hidden;
            overflow-wrap: anywhere;
            transition: transform var(--cal-fast) var(--cal-ease), filter var(--cal-fast) var(--cal-ease);
        }
        .cal-card:active { transform: scale(0.985); filter: brightness(0.96); }
        .cal-card.cal-c-lime { background: var(--cal-lime); }
        .cal-card.cal-c-pink { background: var(--cal-pink); }
        .cal-card.cal-c-blue { background: var(--cal-blue); }
        .cal-card.cal-c-violet { background: var(--cal-violet); color: #FFFFFF !important; }
        .cal-card.cal-c-orange { background: var(--cal-orange); }
        .cal-card.cal-c-green { background: var(--cal-green); }
        .cal-card.cal-c-cyan { background: var(--cal-cyan); }
        .cal-card-top {
            display: flex;
            align-items: flex-start;
            justify-content: space-between;
            gap: 10px;
        }
        .cal-card-title {
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 21px;
            line-height: 1.08;
            letter-spacing: -0.015em;
            flex: 1 1 auto;
            min-width: 0;
        }
        .cal-card-loc {
            flex: 0 1 38%;
            text-align: right;
            min-width: 0;
            font-size: 11.5px;
            line-height: 1.2;
            opacity: 0.72;
            font-weight: 600;
        }
        .cal-card-loc strong {
            display: block;
            font-family: var(--cal-font-display);
            font-size: 14px;
            font-weight: 700;
            opacity: 1;
            overflow-wrap: anywhere;
        }
        .cal-card-bottom {
            display: flex;
            align-items: flex-end;
            justify-content: space-between;
            gap: 10px;
            font-size: 12px;
            font-weight: 600;
            opacity: 0.85;
        }
        .cal-card-meta {
            min-width: 0;
            flex: 1 1 auto;
            display: flex;
            flex-wrap: wrap;
            gap: 4px 8px;
            align-items: center;
        }
        .cal-card-time {
            flex: 0 0 auto;
            font-variant-numeric: tabular-nums;
            white-space: nowrap;
            font-weight: 700;
        }
        .cal-card-pill {
            display: inline-flex;
            align-items: center;
            gap: 3px;
            padding: 2px 7px;
            border-radius: 999px;
            background: rgba(17, 17, 17, 0.12);
            font-size: 10.5px;
            font-weight: 800;
            letter-spacing: 0.03em;
            text-transform: uppercase;
            white-space: nowrap;
        }
        .cal-card.cal-c-violet .cal-card-pill { background: rgba(255, 255, 255, 0.2); }
        .cal-card.cal-card--cancelled {
            background: repeating-linear-gradient(
                -45deg,
                var(--cal-cancel-stripe-bg),
                var(--cal-cancel-stripe-bg) 10px,
                var(--cal-cancel-stripe-fg) 10px,
                var(--cal-cancel-stripe-fg) 20px
            ) !important;
            color: var(--cal-cancel-text) !important;
            border: 1px solid var(--cal-border);
        }
        .cal-card.cal-card--cancelled .cal-card-title { color: var(--cal-cancel-text); }
        .cal-card.cal-card--cancelled .cal-card-pill {
            background: var(--cal-ink);
            color: #111111;
        }

        /* ── Week view ── */
        .cal-week-range {
            margin: 8px 16px 0;
            font-size: 13.5px;
            font-weight: 500;
            color: var(--cal-text-secondary);
        }
        .cal-week {
            margin-top: 8px;
            --cal-week-col-w: 112px;
            --cal-week-gutter-w: 58px;
        }
        .cal-week-days {
            display: grid;
            grid-template-columns: repeat(7, minmax(0, 1fr));
            gap: 3px;
            padding: 0 16px 8px;
            border-bottom: 1px solid var(--cal-border);
        }
        .cal-week-day-head {
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            gap: 1px;
            min-height: 58px;
            border-radius: 14px !important;
            padding: 5px 0 7px;
            color: var(--cal-text-secondary) !important;
            border: 1.5px solid transparent;
            background: var(--cal-day-inactive);
            position: relative;
        }
        .cal-week-day-head.is-today { color: var(--cal-ink) !important; }
        .cal-week-day-head.is-today .cal-week-daynum { color: var(--cal-orange); }
        .cal-week-day-head.is-selected {
            border-color: var(--cal-white);
            background: var(--cal-day-inactive);
            color: var(--cal-ink) !important;
        }
        .cal-week-dayname { font-size: 10px; font-weight: 600; line-height: 1.1; letter-spacing: 0.02em; }
        .cal-week-daynum {
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 19px;
            line-height: 1.1;
            color: var(--cal-ink);
        }
        .cal-week-daydot {
            width: 12px;
            height: 2.5px;
            border-radius: 2px;
            background: var(--cal-orange);
            position: absolute;
            bottom: 3px;
        }
        .cal-week-day-head.is-today .cal-week-daydot { background: var(--cal-lime); }
        .cal-week-scroll {
            overflow-x: auto;
            overflow-y: hidden;
            -webkit-overflow-scrolling: touch;
            overscroll-behavior-x: contain;
            padding: 8px 0 6px;
            scrollbar-width: none;
        }
        .cal-week-scroll::-webkit-scrollbar { display: none; }
        .cal-week-canvas {
            display: flex;
            flex-direction: column;
            width: max-content;
            min-width: 100%;
        }
        .cal-week-row {
            display: grid;
            grid-template-columns: var(--cal-week-gutter-w) auto;
            align-items: stretch;
        }
        .cal-week-gutter {
            position: sticky;
            left: 0;
            z-index: 6;
            background: var(--cal-bg);
            box-shadow: 8px 0 12px -10px rgba(0, 0, 0, 0.9);
        }
        .cal-week-colheads {
            display: grid;
            grid-template-columns: repeat(7, var(--cal-week-col-w));
            gap: 0 2px;
            padding: 0 12px 6px 2px;
        }
        .cal-week-colhead {
            display: flex;
            align-items: baseline;
            justify-content: center;
            gap: 4px;
            min-height: 24px;
            padding: 2px 4px;
            border-radius: 8px !important;
            color: var(--cal-text-secondary) !important;
            font-size: 10px;
            font-weight: 700;
            letter-spacing: 0.03em;
            text-transform: uppercase;
            text-align: center;
            white-space: nowrap;
        }
        .cal-week-colhead b {
            color: var(--cal-ink);
            font-family: var(--cal-font-display);
            font-size: 13px;
            font-weight: 700;
        }
        .cal-week-colhead.is-today b { color: var(--cal-orange); }
        .cal-week-colhead.is-selected {
            background: var(--cal-day-inactive);
            box-shadow: inset 0 0 0 1.5px var(--cal-white);
        }
        .cal-week-allday-row {
            border-bottom: 1px solid var(--cal-border);
            min-height: 40px;
        }
        .cal-week-allday-label {
            font-size: 9px;
            line-height: 1.1;
            font-weight: 700;
            text-transform: uppercase;
            letter-spacing: 0.02em;
            color: var(--cal-text-secondary);
            padding: 9px 4px 8px 8px;
            display: flex;
            align-items: flex-start;
            white-space: nowrap;
        }
        .cal-week-allday-cols {
            display: grid;
            grid-template-columns: repeat(7, var(--cal-week-col-w));
            gap: 0 2px;
            padding: 6px 12px 8px 2px;
            min-height: 38px;
        }
        .cal-week-allday-col {
            display: flex;
            flex-direction: column;
            gap: 3px;
            min-width: 0;
            border-radius: 8px;
        }
        .cal-week-allday-col.is-today { background: rgba(255, 122, 26, 0.05); }
        .cal-week-allday-item {
            width: 100%;
            min-height: 24px;
            padding: 4px 6px;
            border-radius: 8px !important;
            color: #111111 !important;
            font-size: 10.5px;
            font-weight: 800;
            line-height: 1.12;
            overflow: hidden;
            text-align: left;
            white-space: normal;
            word-break: break-word;
            display: -webkit-box;
            -webkit-line-clamp: 2;
            -webkit-box-orient: vertical;
        }
        .cal-week-allday-item.cal-c-lime { background: var(--cal-lime); }
        .cal-week-allday-item.cal-c-pink { background: var(--cal-pink); }
        .cal-week-allday-item.cal-c-blue { background: var(--cal-blue); }
        .cal-week-allday-item.cal-c-violet { background: var(--cal-violet); color: #FFFFFF !important; }
        .cal-week-allday-item.cal-c-orange { background: var(--cal-orange); }
        .cal-week-allday-item.cal-c-green { background: var(--cal-green); }
        .cal-week-allday-item.cal-c-cyan { background: var(--cal-cyan); }

        .cal-week-hour-gutter {
            border-right: 1px solid rgba(44, 48, 56, 0.55);
        }
        .cal-hour-label {
            position: absolute;
            right: 6px;
            transform: translateY(-50%);
            font-size: 10px;
            font-weight: 600;
            color: var(--cal-text-secondary);
            font-variant-numeric: tabular-nums;
            white-space: nowrap;
        }
        .cal-week-cols {
            position: relative;
            display: grid;
            grid-template-columns: repeat(7, var(--cal-week-col-w));
            gap: 0 2px;
            padding: 0 12px 0 2px;
        }
        .cal-week-col {
            position: relative;
            border-left: 1px solid rgba(44, 48, 56, 0.55);
            background-image: repeating-linear-gradient(
                to bottom,
                transparent 0,
                transparent calc(var(--cal-hour-h) - 1px),
                rgba(44, 48, 56, 0.55) calc(var(--cal-hour-h) - 1px),
                rgba(44, 48, 56, 0.55) var(--cal-hour-h)
            );
        }
        .cal-week-col.is-today { background-color: rgba(255, 122, 26, 0.055); }
        .cal-week-col.is-selected:not(.is-today) { background-color: rgba(255, 255, 255, 0.035); }
        .cal-week-event {
            position: absolute;
            display: flex;
            flex-direction: column;
            gap: 1px;
            padding: 4px 5px;
            border-radius: 9px !important;
            color: #111111 !important;
            font-size: 10.5px;
            font-weight: 700;
            line-height: 1.12;
            overflow: hidden;
            text-align: left;
            box-shadow: 0 1px 0 rgba(0, 0, 0, 0.25);
            z-index: 1;
        }
        .cal-week-event.cal-c-lime { background: var(--cal-lime); }
        .cal-week-event.cal-c-pink { background: var(--cal-pink); }
        .cal-week-event.cal-c-blue { background: var(--cal-blue); }
        .cal-week-event.cal-c-violet { background: var(--cal-violet); color: #FFFFFF !important; }
        .cal-week-event.cal-c-orange { background: var(--cal-orange); }
        .cal-week-event.cal-c-green { background: var(--cal-green); }
        .cal-week-event.cal-c-cyan { background: var(--cal-cyan); }
        .cal-week-event-time {
            font-size: 9px;
            font-weight: 700;
            opacity: 0.75;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
        }
        .cal-week-event-title {
            overflow: hidden;
            display: -webkit-box;
            -webkit-line-clamp: 4;
            -webkit-box-orient: vertical;
            overflow-wrap: anywhere;
            hyphens: auto;
            -webkit-hyphens: auto;
        }
        .cal-week-event.cal-card--cancelled {
            background: repeating-linear-gradient(
                -45deg,
                var(--cal-cancel-stripe-bg),
                var(--cal-cancel-stripe-bg) 8px,
                var(--cal-cancel-stripe-fg) 8px,
                var(--cal-cancel-stripe-fg) 16px
            ) !important;
            color: var(--cal-cancel-text) !important;
            border: 1px solid var(--cal-border);
        }
        .cal-now-line {
            position: absolute;
            left: 2px;
            right: 12px;
            height: 2px;
            background: var(--cal-orange);
            z-index: 3;
            pointer-events: none;
        }
        .cal-now-line::before {
            content: "";
            position: absolute;
            left: -4px;
            top: -3px;
            width: 8px;
            height: 8px;
            border-radius: 50%;
            background: var(--cal-orange);
        }

        /* ── Month view ── */
        .cal-month { margin-top: 10px; }
        .cal-month-weekdays {
            display: grid;
            grid-template-columns: repeat(7, minmax(0, 1fr));
            gap: 4px;
            margin-bottom: 6px;
        }
        .cal-month-weekday {
            text-align: center;
            font-size: 11px;
            font-weight: 700;
            letter-spacing: 0.04em;
            color: var(--cal-text-secondary);
            text-transform: uppercase;
            padding: 4px 0;
        }
        .cal-month-grid { display: flex; flex-direction: column; gap: 5px; }
        .cal-month-week {
            display: grid;
            grid-template-columns: repeat(7, minmax(0, 1fr));
            gap: 4px;
        }
        .cal-month-cell {
            position: relative;
            min-height: 86px;
            border-radius: 14px;
            background: var(--cal-day-inactive);
            border: 2px solid transparent;
            padding: 6px 4px 5px;
            display: flex;
            flex-direction: column;
            gap: 3px;
            cursor: pointer;
            overflow: hidden;
            -webkit-tap-highlight-color: transparent;
        }
        .cal-month-cell.is-outside { background: rgba(34, 37, 44, 0.45); }
        .cal-month-cell.is-outside .cal-month-daynum { color: var(--cal-text-secondary); opacity: 0.55; }
        .cal-month-cell.is-selected {
            border-color: var(--cal-white);
            background: var(--cal-day-inactive);
        }
        .cal-month-daynum {
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 15px;
            line-height: 1;
            color: var(--cal-ink);
            width: 24px;
            height: 24px;
            display: inline-flex;
            align-items: center;
            justify-content: center;
            border-radius: 50%;
            flex: 0 0 auto;
        }
        .cal-month-cell.is-today .cal-month-daynum {
            background: var(--cal-orange);
            color: #111111;
        }
        .cal-month-events { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
        .cal-month-pill {
            display: flex;
            align-items: center;
            gap: 2px;
            width: 100%;
            min-height: 16px;
            padding: 2px 4px;
            border-radius: 5px !important;
            background: var(--cal-rail);
            color: #111111 !important;
            font-size: 9px;
            font-weight: 700;
            line-height: 1.12;
            text-align: left;
            overflow: hidden;
        }
        .cal-month-pill.cal-c-lime { background: var(--cal-lime); }
        .cal-month-pill.cal-c-pink { background: var(--cal-pink); }
        .cal-month-pill.cal-c-blue { background: var(--cal-blue); }
        .cal-month-pill.cal-c-violet { background: var(--cal-violet); color: #FFFFFF !important; }
        .cal-month-pill.cal-c-orange { background: var(--cal-orange); }
        .cal-month-pill.cal-c-green { background: var(--cal-green); }
        .cal-month-pill.cal-c-cyan { background: var(--cal-cyan); }
        .cal-month-pill-text {
            flex: 1 1 auto;
            min-width: 0;
            white-space: normal;
            word-break: break-word;
            overflow-wrap: anywhere;
            display: -webkit-box;
            -webkit-line-clamp: 2;
            -webkit-box-orient: vertical;
            overflow: hidden;
        }
        .cal-month-more {
            font-size: 9px;
            font-weight: 700;
            line-height: 1.2;
            color: var(--cal-text-secondary);
            padding-left: 3px;
            white-space: nowrap;
        }

        /* ── States: loading, empty, error ── */
        .cal-skeleton { margin-top: 24px; display: flex; flex-direction: column; gap: 12px; }
        .cal-skel {
            border-radius: 16px;
            background: linear-gradient(90deg, var(--cal-day-inactive) 0%, #2A2E37 50%, var(--cal-day-inactive) 100%);
            background-size: 200% 100%;
            animation: cal-shimmer 1.3s linear infinite;
        }
        .cal-skel-title { height: 46px; width: 68%; border-radius: 12px; }
        .cal-skel-sub { height: 16px; width: 45%; border-radius: 8px; }
        .cal-skel-card { height: 86px; width: 100%; border-radius: var(--cal-radius-card); }
        .cal-empty,
        .cal-error {
            margin-top: 34px;
            display: flex;
            flex-direction: column;
            align-items: center;
            text-align: center;
            gap: 8px;
            padding: 28px 18px;
            background: var(--cal-tab-bar);
            border: 1px solid var(--cal-border);
            border-radius: var(--cal-radius-sheet);
        }
        .cal-empty-icon {
            width: 52px;
            height: 52px;
            border-radius: 16px;
            background: var(--cal-day-inactive);
            display: flex;
            align-items: center;
            justify-content: center;
            color: var(--cal-orange);
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 24px;
            margin-bottom: 4px;
        }
        .cal-empty-title,
        .cal-error-title {
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 20px;
            letter-spacing: -0.015em;
            color: var(--cal-ink);
            margin: 0;
        }
        .cal-empty-text,
        .cal-error-text {
            font-size: 13.5px;
            line-height: 1.45;
            color: var(--cal-text-secondary);
            max-width: 280px;
            margin: 0;
        }
        .cal-empty-actions,
        .cal-error-actions {
            display: flex;
            flex-wrap: wrap;
            justify-content: center;
            gap: 8px;
            margin-top: 10px;
        }
        .cal-btn {
            display: inline-flex;
            align-items: center;
            justify-content: center;
            gap: 6px;
            min-height: 44px;
            padding: 0 22px !important;
            border-radius: 14px !important;
            font-size: 13.5px;
            font-weight: 700;
            text-align: center !important;
            white-space: nowrap;
        }
        .cal-btn-primary { background: var(--cal-orange) !important; background-color: var(--cal-orange) !important; color: #111111 !important; }
        .cal-btn-secondary { background: var(--cal-day-inactive) !important; background-color: var(--cal-day-inactive) !important; color: var(--cal-ink) !important; }
        .cal-btn-ghost { background: transparent !important; color: var(--cal-text-subtitle) !important; border: 1px solid var(--cal-border) !important; }
        .cal-btn-danger { background: rgba(220, 38, 38, 0.16) !important; color: #FECACA !important; border: 1px solid #DC2626 !important; }
        .cal-btn[disabled] { opacity: 0.55; }

        .cal-month-hint {
            margin-top: 12px;
            padding: 12px 14px;
            border-radius: 16px;
            background: var(--cal-tab-bar);
            border: 1px solid var(--cal-border);
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 10px;
            color: var(--cal-text-secondary);
            font-size: 13px;
            line-height: 1.35;
        }
        .cal-month-hint .cal-btn { min-height: 38px; padding: 0 12px; font-size: 12.5px; }
        .cal-error-banner {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 10px;
            margin-top: 10px;
            padding: 10px 12px;
            border-radius: 14px;
            background: rgba(220, 38, 38, 0.14);
            border: 1px solid rgba(248, 113, 113, 0.45);
            color: #FECACA;
            font-size: 12.5px;
        }
        .cal-error-banner button {
            flex: 0 0 auto;
            font-size: 12.5px;
            font-weight: 700;
            color: var(--cal-ink) !important;
            text-decoration: underline;
            min-height: 32px;
        }

        /* ── Sheets (detail / create / confirm) ── */
        .cal-sheet-layer {
            position: absolute;
            inset: 0;
            z-index: 20;
            display: flex;
            flex-direction: column;
            justify-content: flex-end;
        }
        .cal-sheet-backdrop {
            position: absolute;
            inset: 0;
            background: rgba(0, 0, 0, 0.64);
            animation: cal-fade var(--cal-fast) var(--cal-ease);
        }
        .cal-sheet {
            position: relative;
            z-index: 1;
            max-height: 92%;
            overflow-y: auto;
            -webkit-overflow-scrolling: touch;
            overscroll-behavior: contain;
            background: var(--cal-surface);
            color: var(--cal-ink);
            border-radius: var(--cal-radius-sheet) var(--cal-radius-sheet) 0 0;
            border-top: 1px solid var(--cal-border);
            padding: 10px 20px calc(20px + env(safe-area-inset-bottom, 0px));
            animation: cal-sheet-up var(--cal-medium) var(--cal-ease);
            box-shadow: 0 -18px 50px rgba(0, 0, 0, 0.45);
        }
        .cal-sheet-handle {
            width: 40px;
            height: 4px;
            border-radius: 999px;
            background: var(--cal-rail);
            margin: 0 auto 12px;
        }
        .cal-sheet-head {
            display: flex;
            align-items: flex-start;
            justify-content: space-between;
            gap: 12px;
        }
        .cal-sheet-kicker {
            font-size: 11px;
            font-weight: 700;
            letter-spacing: 0.08em;
            text-transform: uppercase;
            color: var(--cal-text-secondary);
            margin-bottom: 4px;
        }
        .cal-sheet-title {
            margin: 0;
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 25px;
            line-height: 1.08;
            letter-spacing: -0.02em;
            color: var(--cal-ink);
            overflow-wrap: anywhere;
        }
        .cal-sheet-close {
            flex: 0 0 auto;
            width: 40px;
            height: 40px;
            border-radius: 50% !important;
            background: var(--cal-day-inactive);
            color: var(--cal-ink) !important;
            font-size: 22px;
            line-height: 1;
            display: inline-flex;
            align-items: center;
            justify-content: center;
        }
        .cal-detail-accent {
            height: 6px;
            width: 64px;
            border-radius: 999px;
            margin: 14px 0 4px;
            background: var(--cal-lime);
        }
        .cal-detail-accent.cal-c-lime { background: var(--cal-lime); }
        .cal-detail-accent.cal-c-pink { background: var(--cal-pink); }
        .cal-detail-accent.cal-c-blue { background: var(--cal-blue); }
        .cal-detail-accent.cal-c-violet { background: var(--cal-violet); }
        .cal-detail-accent.cal-c-orange { background: var(--cal-orange); }
        .cal-detail-accent.cal-c-green { background: var(--cal-green); }
        .cal-detail-accent.cal-c-cyan { background: var(--cal-cyan); }
        .cal-detail-badges { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
        .cal-badge {
            display: inline-flex;
            align-items: center;
            padding: 4px 9px;
            border-radius: 999px;
            background: var(--cal-day-inactive);
            color: var(--cal-text-subtitle);
            font-size: 11px;
            font-weight: 700;
            letter-spacing: 0.03em;
        }
        .cal-badge.is-alert { background: rgba(248, 113, 113, 0.16); color: #FECACA; }
        .cal-badge.is-plugin { background: rgba(163, 217, 0, 0.14); color: var(--cal-lime); }
        .cal-detail-grid {
            display: flex;
            flex-direction: column;
            gap: 0;
            margin-top: 16px;
            border-top: 1px solid var(--cal-border);
        }
        .cal-detail-row {
            display: grid;
            grid-template-columns: 92px minmax(0, 1fr);
            gap: 10px;
            padding: 11px 0;
            border-bottom: 1px solid var(--cal-border);
        }
        .cal-detail-label {
            font-size: 11px;
            font-weight: 700;
            letter-spacing: 0.06em;
            text-transform: uppercase;
            color: var(--cal-text-secondary);
            padding-top: 2px;
        }
        .cal-detail-value {
            font-size: 14px;
            line-height: 1.45;
            color: var(--cal-ink);
            overflow-wrap: anywhere;
            white-space: pre-line;
        }
        .cal-detail-value strong { font-weight: 700; }
        .cal-detail-value.is-muted { color: var(--cal-text-secondary); }
        .cal-detail-section { margin-top: 18px; }
        .cal-detail-section-title {
            font-size: 11px;
            font-weight: 700;
            letter-spacing: 0.08em;
            text-transform: uppercase;
            color: var(--cal-text-secondary);
            margin-bottom: 8px;
        }
        .cal-detail-description {
            font-size: 14.5px;
            line-height: 1.55;
            color: var(--cal-text-subtitle);
            white-space: pre-line;
            overflow-wrap: anywhere;
            background: var(--cal-day-inactive);
            border-radius: 16px;
            padding: 13px 14px;
        }
        .cal-attendee-list { display: flex; flex-direction: column; gap: 6px; }
        .cal-attendee {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 10px;
            padding: 9px 12px;
            background: var(--cal-day-inactive);
            border-radius: 12px;
            font-size: 13.5px;
        }
        .cal-attendee-name { overflow-wrap: anywhere; }
        .cal-attendee-status {
            flex: 0 0 auto;
            font-size: 10.5px;
            font-weight: 700;
            text-transform: uppercase;
            letter-spacing: 0.04em;
            color: var(--cal-text-secondary);
        }
        .cal-attendee-status.is-accepted { color: var(--cal-lime); }
        .cal-attendee-status.is-declined { color: #FCA5A5; }
        .cal-detail-note {
            margin-top: 16px;
            padding: 11px 12px;
            border-radius: 14px;
            background: var(--cal-day-inactive);
            color: var(--cal-text-secondary);
            font-size: 12.5px;
            line-height: 1.45;
        }
        .cal-detail-actions {
            display: flex;
            flex-wrap: wrap;
            gap: 8px;
            margin-top: 20px;
        }
        .cal-detail-actions .cal-btn { flex: 1 1 auto; }
        .cal-series-box {
            margin-top: 16px;
            padding: 14px;
            border-radius: 16px;
            background: var(--cal-day-inactive);
            border: 1px solid var(--cal-border);
        }
        .cal-series-box-title {
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 17px;
            margin-bottom: 4px;
        }
        .cal-series-box-text {
            font-size: 12.5px;
            color: var(--cal-text-secondary);
            line-height: 1.45;
            margin-bottom: 10px;
        }
        .cal-series-options { display: flex; flex-direction: column; gap: 7px; }
        .cal-series-options .cal-btn-secondary { background: var(--cal-surface); }

        /* ── Create form sheet ── */
        .cal-create-form { margin-top: 14px; display: flex; flex-direction: column; gap: 13px; }
        .cal-field { display: flex; flex-direction: column; gap: 5px; }
        .cal-field-row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
        .cal-field label,
        .cal-form-label {
            font-size: 11.5px;
            font-weight: 700;
            letter-spacing: 0.05em;
            text-transform: uppercase;
            color: var(--cal-text-secondary);
        }
        .cal-input,
        .cal-select,
        .cal-textarea {
            width: 100%;
            min-height: 46px;
            padding: 10px 12px;
            border-radius: var(--cal-radius-control);
            border: 1px solid var(--cal-border);
            background: var(--cal-day-inactive);
            color: var(--cal-ink);
            font-family: var(--cal-font-body);
            font-size: 15px;
            line-height: 1.3;
            outline: none;
        }
        .cal-input::placeholder { color: #7C8290; }
        .cal-input:focus, .cal-select:focus, .cal-textarea:focus { border-color: var(--cal-orange); }
        .cal-select {
            -webkit-appearance: none;
            appearance: none;
            background-image: linear-gradient(45deg, transparent 50%, #9BA0AA 50%), linear-gradient(135deg, #9BA0AA 50%, transparent 50%);
            background-position: calc(100% - 18px) 20px, calc(100% - 13px) 20px;
            background-size: 5px 5px, 5px 5px;
            background-repeat: no-repeat;
            padding-right: 32px;
        }
        .cal-input[type="date"], .cal-input[type="time"] {
            color-scheme: dark;
            min-width: 0;
        }
        .cal-field.is-invalid .cal-input,
        .cal-field.is-invalid .cal-select { border-color: var(--cal-danger); }
        .cal-field-error {
            font-size: 12px;
            color: #FCA5A5;
            line-height: 1.3;
        }
        .cal-switch-row {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 12px;
            min-height: 48px;
            padding: 8px 12px;
            border-radius: var(--cal-radius-control);
            background: var(--cal-day-inactive);
            border: 1px solid var(--cal-border);
        }
        .cal-switch-row span { font-size: 14px; font-weight: 600; color: var(--cal-ink); }
        .cal-switch {
            position: relative;
            width: 46px;
            height: 28px;
            flex: 0 0 auto;
            border-radius: 999px;
            background: var(--cal-rail);
            transition: background var(--cal-fast) var(--cal-ease);
        }
        .cal-switch::after {
            content: "";
            position: absolute;
            top: 3px;
            left: 3px;
            width: 22px;
            height: 22px;
            border-radius: 50%;
            background: var(--cal-ink);
            transition: transform var(--cal-fast) var(--cal-ease);
        }
        .cal-switch-input { position: absolute; opacity: 0; width: 1px; height: 1px; }
        .cal-switch-input:checked + .cal-switch { background: var(--cal-orange); }
        .cal-switch-input:checked + .cal-switch::after { transform: translateX(18px); background: #111111; }
        .cal-switch-input:focus-visible + .cal-switch { outline: 2px solid var(--cal-orange); outline-offset: 2px; }
        .cal-create-times.is-hidden { display: none; }
        .cal-form-alert {
            padding: 10px 12px;
            border-radius: 12px;
            background: rgba(220, 38, 38, 0.16);
            border: 1px solid rgba(248, 113, 113, 0.5);
            color: #FECACA;
            font-size: 13px;
            line-height: 1.4;
        }
        .cal-create-actions { display: flex; flex-direction: column; gap: 8px; margin-top: 16px; }
        .cal-create-actions-row { display: flex; gap: 8px; }
        .cal-create-actions-row .cal-btn { flex: 1 1 0; }
        .cal-create-more { width: 100%; }
        .cal-create-hint { font-size: 12px; color: var(--cal-text-secondary); line-height: 1.4; }

        /* ── Delete confirmation ── */
        .cal-confirm-text {
            margin: 12px 0 0;
            font-size: 14px;
            line-height: 1.5;
            color: var(--cal-text-subtitle);
            overflow-wrap: anywhere;
        }
        .cal-confirm-warning {
            margin-top: 10px;
            font-size: 12.5px;
            color: #FCA5A5;
            line-height: 1.4;
        }
        .cal-confirm-actions { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 18px; }
        .cal-confirm-actions .cal-btn { flex: 1 1 auto; }

        /* ── Toast ── */
        .cal-toast {
            position: absolute;
            left: 20px;
            right: 20px;
            bottom: calc(18px + env(safe-area-inset-bottom, 0px));
            z-index: 40;
            padding: 12px 14px;
            border-radius: 16px;
            background: var(--cal-ink);
            color: #111111;
            font-size: 13.5px;
            font-weight: 700;
            line-height: 1.35;
            box-shadow: 0 10px 30px rgba(0, 0, 0, 0.4);
            animation: cal-fade var(--cal-fast) var(--cal-ease);
            overflow-wrap: anywhere;
        }
        .cal-toast.is-error { background: #FEE2E2; color: #7F1D1D; }

        /* ── Native create/edit form page skin ── */
        html.surfskin-cal-form-page,
        html.surfskin-cal-form-page body {
            background: var(--cal-bg) !important;
            color: var(--cal-ink) !important;
            min-height: 100% !important;
            overflow-y: auto !important;
        }
        html.surfskin-cal-form-page #sidebar-wrapper,
        html.surfskin-cal-form-page #sidebar,
        html.surfskin-cal-form-page .sidebar,
        html.surfskin-cal-form-page #topbar,
        html.surfskin-cal-form-page nav.navbar,
        html.surfskin-cal-form-page .navbar,
        html.surfskin-cal-form-page .breadcrumb,
        html.surfskin-cal-form-page footer,
        html.surfskin-cal-form-page body > .modal,
        html.surfskin-cal-form-page body > .modal-backdrop,
        html.surfskin-cal-form-page #messages,
        html.surfskin-cal-form-page .alert:not(.cal-form-alert):not(.alert-danger):not(.alert-success):not(.alert-info) {
            display: none !important;
        }
        html.surfskin-cal-form-page #page-content-wrapper {
            margin-left: 0 !important;
            width: 100% !important;
            max-width: 100% !important;
            padding: 0 !important;
        }
        html.surfskin-cal-form-page #content,
        html.surfskin-cal-form-page .page-content {
            margin: 0 !important;
            padding: 0 !important;
            width: 100% !important;
            max-width: 100% !important;
            background: transparent !important;
        }
        html.surfskin-cal-form-page .row { margin-left: 0 !important; margin-right: 0 !important; }
        html.surfskin-cal-form-page .col-xs-12,
        html.surfskin-cal-form-page [class*="col-"] {
            padding-left: 0 !important;
            padding-right: 0 !important;
            float: none !important;
            width: 100% !important;
        }
        html.surfskin-cal-form-page #surfskin-cal-form-header {
            padding: calc(14px + env(safe-area-inset-top, 0px)) 20px 8px;
            background: var(--cal-bg) !important;
            background-color: var(--cal-bg) !important;
            color: var(--cal-ink) !important;
            border-color: transparent !important;
            font-family: var(--cal-font-body);
            position: sticky;
            top: 0;
            z-index: 20;
        }
        #surfskin-cal-form-header .cal-form-head-row {
            display: flex;
            align-items: center;
            gap: 12px;
        }
        #surfskin-cal-form-header .cal-form-back {
            width: 42px;
            height: 42px;
            border-radius: 50%;
            border: 0;
            background: var(--cal-day-inactive);
            color: var(--cal-ink);
            font-size: 22px;
            line-height: 1;
            display: inline-flex;
            align-items: center;
            justify-content: center;
            flex: 0 0 auto;
            cursor: pointer;
        }
        #surfskin-cal-form-header .cal-form-kicker {
            font-size: 11px;
            font-weight: 700;
            letter-spacing: 0.08em;
            text-transform: uppercase;
            color: var(--cal-text-secondary);
        }
        #surfskin-cal-form-header .cal-form-title {
            margin: 2px 0 0;
            font-family: var(--cal-font-display);
            font-weight: 700;
            font-size: 27px;
            line-height: 1.05;
            letter-spacing: -0.025em;
            color: var(--cal-ink);
        }
        #surfskin-cal-form-header .cal-form-sub {
            margin: 5px 0 0 54px;
            font-size: 12.5px;
            color: var(--cal-text-secondary);
            line-height: 1.35;
        }
        html.surfskin-cal-form-page #content {
            padding-bottom: 118px !important;
        }
        html.surfskin-cal-form-page .panel {
            background: var(--cal-tab-bar) !important;
            border: 1px solid var(--cal-border) !important;
            border-radius: 20px !important;
            box-shadow: none !important;
            margin: 10px 14px 14px !important;
            overflow: hidden;
        }
        html.surfskin-cal-form-page .panel-heading,
        html.surfskin-cal-form-page .panel-body {
            background: transparent !important;
            border-color: var(--cal-border) !important;
            color: var(--cal-ink) !important;
            padding: 14px !important;
        }
        html.surfskin-cal-form-page .nav-tabs {
            border-bottom: 1px solid var(--cal-border) !important;
            margin-bottom: 4px;
        }
        html.surfskin-cal-form-page .nav-tabs > li > a {
            color: var(--cal-text-secondary) !important;
            border: 0 !important;
            font-weight: 600;
            font-size: 13px;
            padding: 8px 12px;
            background: transparent !important;
        }
        html.surfskin-cal-form-page .nav-tabs > li.active > a {
            color: var(--cal-ink) !important;
            background: var(--cal-day-inactive) !important;
            border-radius: 999px !important;
        }
        html.surfskin-cal-form-page .form-horizontal .form-group {
            margin-left: 0 !important;
            margin-right: 0 !important;
            margin-bottom: 13px !important;
            display: flex;
            flex-direction: column;
        }
        html.surfskin-cal-form-page .form-horizontal .control-label,
        html.surfskin-cal-form-page label {
            width: 100% !important;
            float: none !important;
            text-align: left !important;
            padding: 0 0 5px !important;
            font-family: var(--cal-font-body);
            font-size: 11.5px !important;
            font-weight: 700 !important;
            letter-spacing: 0.05em;
            text-transform: uppercase;
            color: var(--cal-text-secondary) !important;
            line-height: 1.3;
        }
        html.surfskin-cal-form-page label.radio-inline,
        html.surfskin-cal-form-page label.checkbox-inline {
            display: inline-flex !important;
            align-items: center;
            gap: 6px;
            width: auto !important;
            text-transform: none;
            letter-spacing: 0;
            font-size: 13.5px !important;
            color: var(--cal-text-subtitle) !important;
            padding: 6px 8px !important;
            margin: 2px 4px 2px 0 !important;
            background: var(--cal-day-inactive);
            border-radius: 10px;
        }
        html.surfskin-cal-form-page .form-horizontal [class*="col-"] {
            width: 100% !important;
            float: none !important;
            padding-left: 0 !important;
            padding-right: 0 !important;
        }
        html.surfskin-cal-form-page input[type="text"],
        html.surfskin-cal-form-page input[type="date"],
        html.surfskin-cal-form-page input[type="time"],
        html.surfskin-cal-form-page input[type="number"],
        html.surfskin-cal-form-page input[type="email"],
        html.surfskin-cal-form-page input[type="search"],
        html.surfskin-cal-form-page select,
        html.surfskin-cal-form-page textarea,
        html.surfskin-cal-form-page .selectize-input {
            width: 100% !important;
            min-height: 46px !important;
            padding: 10px 12px !important;
            border-radius: 12px !important;
            border: 1px solid var(--cal-border) !important;
            background: var(--cal-day-inactive) !important;
            color: var(--cal-ink) !important;
            font-family: var(--cal-font-body) !important;
            font-size: 15px !important;
            line-height: 1.35 !important;
            box-shadow: none !important;
            color-scheme: dark;
        }
        html.surfskin-cal-form-page textarea { min-height: 96px !important; resize: vertical; }
        html.surfskin-cal-form-page select {
            height: auto !important;
            padding-right: 32px !important;
            -webkit-appearance: none;
            appearance: none;
            background-image: linear-gradient(45deg, transparent 50%, #9BA0AA 50%), linear-gradient(135deg, #9BA0AA 50%, transparent 50%) !important;
            background-position: calc(100% - 18px) 20px, calc(100% - 13px) 20px !important;
            background-size: 5px 5px, 5px 5px !important;
            background-repeat: no-repeat !important;
        }
        html.surfskin-cal-form-page input:focus,
        html.surfskin-cal-form-page select:focus,
        html.surfskin-cal-form-page textarea:focus,
        html.surfskin-cal-form-page .selectize-input.focus {
            border-color: var(--cal-orange) !important;
            outline: none !important;
            box-shadow: 0 0 0 2px rgba(255, 122, 26, 0.25) !important;
        }
        html.surfskin-cal-form-page input[type="checkbox"],
        html.surfskin-cal-form-page input[type="radio"] {
            accent-color: var(--cal-orange);
            width: 18px;
            height: 18px;
            vertical-align: middle;
        }
        html.surfskin-cal-form-page .input-group-addon {
            background: var(--cal-rail) !important;
            border: 1px solid var(--cal-border) !important;
            color: var(--cal-text-subtitle) !important;
            border-radius: 12px !important;
        }
        html.surfskin-cal-form-page .help-block,
        html.surfskin-cal-form-page .form_help_date_format {
            font-size: 11.5px !important;
            color: var(--cal-text-secondary) !important;
            margin: 4px 0 0 !important;
        }
        html.surfskin-cal-form-page .form-horizontal .form-group .help-block {
            order: 3;
        }
        html.surfskin-cal-form-page .has-error input,
        html.surfskin-cal-form-page .has-error select,
        html.surfskin-cal-form-page .has-error textarea,
        html.surfskin-cal-form-page .has-error .selectize-input {
            border-color: #F87171 !important;
        }
        html.surfskin-cal-form-page .has-error .help-block,
        html.surfskin-cal-form-page .help-block.error {
            color: #FCA5A5 !important;
        }
        html.surfskin-cal-form-page .alert {
            border-radius: 14px !important;
            border: 1px solid var(--cal-border);
            font-size: 13px;
            margin: 10px 0;
        }
        html.surfskin-cal-form-page .alert-danger {
            background: rgba(220, 38, 38, 0.16) !important;
            border-color: rgba(248, 113, 113, 0.5) !important;
            color: #FECACA !important;
        }
        html.surfskin-cal-form-page .alert-success {
            background: rgba(31, 191, 117, 0.14) !important;
            border-color: rgba(31, 191, 117, 0.45) !important;
            color: #A7F3D0 !important;
        }
        html.surfskin-cal-form-page .alert-info {
            background: var(--cal-day-inactive) !important;
            border-color: var(--cal-border) !important;
            color: var(--cal-text-subtitle) !important;
        }
        html.surfskin-cal-form-page .selectize-dropdown,
        html.surfskin-cal-form-page .selectize-dropdown-content,
        html.surfskin-cal-form-page .autocomplete-suggestions {
            background: var(--cal-surface) !important;
            color: var(--cal-ink) !important;
            border: 1px solid var(--cal-border) !important;
            border-radius: 12px !important;
            font-size: 14px !important;
        }
        html.surfskin-cal-form-page .selectize-dropdown .active,
        html.surfskin-cal-form-page .autocomplete-suggestion:hover {
            background: var(--cal-day-inactive) !important;
            color: var(--cal-ink) !important;
        }
        html.surfskin-cal-form-page .selectize-control.multi .selectize-input > div {
            background: var(--cal-orange) !important;
            color: #111111 !important;
            border-radius: 999px !important;
            border: 0 !important;
            font-weight: 700;
            font-size: 12px;
            padding: 3px 9px !important;
        }
        html.surfskin-cal-form-page .datepicker,
        html.surfskin-cal-form-page .datetimepicker,
        html.surfskin-cal-form-page .bootstrap-datetimepicker-widget {
            background: var(--cal-surface) !important;
            color: var(--cal-ink) !important;
            border: 1px solid var(--cal-border) !important;
            border-radius: 16px !important;
        }
        html.surfskin-cal-form-page .bootstrap-datetimepicker-widget a,
        html.surfskin-cal-form-page .bootstrap-datetimepicker-widget th,
        html.surfskin-cal-form-page .bootstrap-datetimepicker-widget td {
            color: var(--cal-ink) !important;
        }
        html.surfskin-cal-form-page .collection-add,
        html.surfskin-cal-form-page #eventForm_alarms .btn,
        html.surfskin-cal-form-page #eventForm_alarms a.btn {
            min-height: 40px;
            border-radius: 12px !important;
            border: 1px solid var(--cal-border) !important;
            background: var(--cal-day-inactive) !important;
            color: var(--cal-ink) !important;
            font-weight: 700;
            font-size: 13px;
            display: inline-flex;
            align-items: center;
            padding: 0 12px;
        }
        html.surfskin-cal-form-page .bc-collection.list-group { margin: 0 0 8px !important; }
        html.surfskin-cal-form-page .bc-collection.list-group li {
            background: var(--cal-day-inactive) !important;
            border: 1px solid var(--cal-border) !important;
            border-radius: 14px !important;
            padding: 10px !important;
            margin-bottom: 8px !important;
            color: var(--cal-ink) !important;
        }
        html.surfskin-cal-form-page .form-group.recurring-create-container,
        html.surfskin-cal-form-page .form-group.invite-participants-container {
            padding: 12px !important;
            background: var(--cal-day-inactive) !important;
            border: 1px solid var(--cal-border) !important;
            border-radius: 14px !important;
        }
        html.surfskin-cal-form-page .recurring {
            border: 1px solid var(--cal-border) !important;
            border-radius: 14px !important;
            padding: 12px !important;
            background: rgba(0, 0, 0, 0.16) !important;
            margin-top: 8px !important;
        }
        html.surfskin-cal-form-page .cal-native-hidden,
        html.surfskin-cal-form-page #eventForm_submit,
        html.surfskin-cal-form-page #eventForm_delete,
        html.surfskin-cal-form-page .event-form-action-delete { display: none !important; }
        #surfskin-cal-form-bar {
            position: fixed;
            left: 0;
            right: 0;
            bottom: 0;
            z-index: 30;
            display: flex;
            gap: 8px;
            padding: 10px 14px calc(10px + env(safe-area-inset-bottom, 0px));
            background: rgba(23, 25, 29, 0.97);
            border-top: 1px solid var(--cal-border);
            font-family: var(--cal-font-body);
        }
        #surfskin-cal-form-bar button {
            min-height: 48px;
            border-radius: 14px;
            border: 0;
            font-family: var(--cal-font-body);
            font-size: 14px;
            font-weight: 800;
            cursor: pointer;
            padding: 0 14px;
        }
        #surfskin-cal-form-bar .cal-form-save {
            flex: 1 1 auto;
            background: var(--cal-orange);
            color: #111111;
        }
        #surfskin-cal-form-bar .cal-form-cancel {
            flex: 0 0 auto;
            background: var(--cal-day-inactive);
            color: var(--cal-ink);
        }
        #surfskin-cal-form-bar .cal-form-delete {
            flex: 0 0 auto;
            background: rgba(220, 38, 38, 0.16);
            color: #FECACA;
            border: 1px solid #DC2626;
        }
        #surfskin-cal-form-bar button[disabled] { opacity: 0.55; }
        #surfskin-cal-form-error {
            display: none;
            margin: 10px 14px 0;
            padding: 11px 12px;
            border-radius: 14px;
            background: rgba(220, 38, 38, 0.16);
            border: 1px solid rgba(248, 113, 113, 0.5);
            color: #FECACA;
            font-family: var(--cal-font-body);
            font-size: 13px;
            line-height: 1.4;
        }
        #surfskin-cal-form-error.is-visible { display: block; }
        html.surfskin-cal-form-page .jconfirm .jconfirm-box {
            background: var(--cal-surface) !important;
            color: var(--cal-ink) !important;
            border: 1px solid var(--cal-border) !important;
            border-radius: 20px !important;
        }
        html.surfskin-cal-form-page .jconfirm .jconfirm-box .jconfirm-title-c,
        html.surfskin-cal-form-page .jconfirm .jconfirm-box .jconfirm-content {
            color: var(--cal-ink) !important;
        }
        html.surfskin-cal-form-page .jconfirm .jconfirm-box .btn-danger {
            background: #DC2626; color: #fff; border-radius: 12px; border: 0;
        }
        html.surfskin-cal-form-page .jconfirm .jconfirm-box .btn-default {
            background: var(--cal-day-inactive); color: var(--cal-ink); border-radius: 12px; border: 1px solid var(--cal-border);
        }

        /* ── Motion ── */
        /* Compact chrome for landscape phones with very short WebView heights. */
        @media (max-height: 430px) {
            #surfskin-calendar .cal-topbar { padding: 4px 14px 5px; }
            .cal-brand-row { min-height: 32px; gap: 6px; }
            .cal-nav-btn { height: 32px; width: 32px; font-size: 24px; }
            .cal-period-label { padding: 1px 4px; }
            .cal-month-label { font-size: 19px; }
            .cal-year-label { font-size: 10px; margin-top: 0; }
            .cal-today-btn { height: 30px; padding: 0 10px; font-size: 12px; }
            .cal-add-btn { height: 32px; padding: 0 12px; font-size: 12.5px; }
            .cal-view-switch { margin-top: 4px; padding: 3px; }
            .cal-view-btn { height: 28px; font-size: 12px; }
            .cal-scroll { padding-bottom: 14px; }
            .cal-day-name { font-size: 38px; }
            .cal-week-range { margin-top: 4px; }
            .cal-week { margin-top: 4px; }
        }
        @media (max-height: 430px) and (min-width: 600px) {
            #surfskin-calendar .cal-topbar {
                display: grid;
                grid-template-columns: minmax(0, 1fr) 300px;
                align-items: center;
                column-gap: 16px;
                padding: 4px 16px;
            }
            #surfskin-calendar .cal-topbar .cal-brand-row { grid-column: 1; }
            #surfskin-calendar .cal-topbar .cal-view-switch { grid-column: 2; width: 300px; margin-top: 0; }
            #surfskin-calendar .cal-topbar .cal-refresh-bar { grid-column: 1 / -1; margin: 2px -16px -4px; }
        }

        @keyframes cal-fade { from { opacity: 0; } to { opacity: 1; } }
        @keyframes cal-sheet-up { from { transform: translateY(24px); opacity: 0.6; } to { transform: translateY(0); opacity: 1; } }
        @keyframes cal-slide { from { transform: translateX(-110%); } to { transform: translateX(350%); } }
        @keyframes cal-shimmer { from { background-position: 200% 0; } to { background-position: -200% 0; } }
        @media (prefers-reduced-motion: reduce) {
            #surfskin-calendar *,
            #surfskin-calendar *::before,
            #surfskin-calendar *::after,
            #surfskin-cal-form-header *,
            #surfskin-cal-form-bar * {
                animation-duration: 0.001ms !important;
                animation-iteration-count: 1 !important;
                transition-duration: 0.001ms !important;
            }
        }
        @media (max-width: 350px) {
            #surfskin-calendar .cal-topbar { padding-left: 14px; padding-right: 14px; }
            .cal-scroll { padding-left: 14px; padding-right: 14px; }
            .cal-day-strip-wrap { margin-left: -14px; margin-right: -14px; padding-left: 14px; padding-right: 14px; }
            .cal-add-btn { padding: 0 10px; }
            .cal-today-btn { padding: 0 9px; }
            .cal-month-label { font-size: 20px; }
            .cal-detail-row { grid-template-columns: 78px minmax(0, 1fr); }
        }
        @media (orientation: landscape) and (min-height: 431px) and (max-height: 500px) {
            #surfskin-calendar .cal-topbar { padding-top: calc(6px + env(safe-area-inset-top, 0px)); padding-bottom: 6px; }
            #surfskin-calendar .cal-topbar .cal-view-switch { margin-top: 6px; }
            .cal-day-head { margin-top: 10px; }
            .cal-day-name { font-size: 32px; }
            .cal-sheet { max-height: 96%; }
        }
    """.trimIndent()
}
