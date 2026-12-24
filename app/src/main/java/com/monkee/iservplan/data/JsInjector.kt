package com.monkee.iservplan.data

/**
 * Builds the JavaScript skin, filter, and extractor injected into the IServ WebView.
 *
 * Designed as an idempotent singleton controller (`window.__isp`) so repeated invocations
 * cleanly update configuration without stacking duplicate intervals or MutationObservers.
 */
object JsInjector {

    fun buildFilterScript(
        courses: List<String>,
        darkMode: Boolean,
        hideNav: Boolean
    ): String {
        val coursesJson = courses.joinToString(",") {
            val escaped = it
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", " ")
                .replace("\r", " ")
            "\"$escaped\""
        }
        val darkFlag = if (darkMode) "true" else "false"
        val hideNavFlag = if (hideNav) "true" else "false"

        return """
        (function() {
            'use strict';

            var NEW_CONFIG = {
                courses: [$coursesJson],
                darkMode: $darkFlag,
                hideNav: $hideNavFlag
            };

            if (!window.__isp) {
                window.__isp = {
                    config: NEW_CONFIG,
                    initialized: false,
                    intervalId: null,
                    observers: new WeakMap(),
                    hookedFrames: new WeakSet(),
                    autoNavAttemptedUrl: '',
                    lastExtractedHash: '',
                    lastAllExtractedHash: ''
                };
            } else {
                window.__isp.config = NEW_CONFIG;
            }

            if (window.__isp.initialized) {
                window.__isp.runAll();
                return;
            }
            window.__isp.initialized = true;

            var STATE = window.__isp;

            /* ── Keywords ──────────────────────────────────────────────────────── */
            var CANCEL_KW = ['entfall', 'ausfall', 'fällt aus', 'faellt aus', 'entfällt', 'entfaellt', 'cancelled', 'canceled', 'abgesagt', 'gestrichen'];
            var SUBST_KW  = ['vertretung', 'vertr.', 'statt', 'vertret', 'vtr'];
            var EVA_KW    = ['eva', 'eigenverantw', 'selbstständig', 'selbststaendig', 'selbststudium'];
            var ROOM_KW   = ['raumänderung', 'raum-änd', 'raum-aend', 'raumwechsel', 'raumtausch'];
            var SHIFT_KW  = ['verlegt', 'verlegung', 'verschoben', 'tausch'];

            /* ── Helpers ───────────────────────────────────────────────────────── */
            function isLoginPage(doc) {
                try {
                    if (window.location.href.indexOf('/login') !== -1 ||
                        window.location.href.indexOf('/auth/auth') !== -1) {
                        return true;
                    }
                    return !!doc.querySelector('#login-form, #password_login, input[name="_password"]');
                } catch (e) {
                    return false;
                }
            }

            function isPrintPage(doc) {
                try {
                    var href = (doc && doc.location && doc.location.href) ? doc.location.href : window.location.href;
                    if (href.indexOf('/iserv/job/') !== -1) {
                        return true;
                    }
                    return !!(doc && doc.querySelector('table.printerchoice, .print-job form[name="print"], form[name="print"] input[name="print[printerchoice]"]'));
                } catch (e) {
                    return false;
                }
            }

            /* ISP_TIMETABLE_PATH_START */
            function isTimetablePagePath() {
                try {
                    var rawPath = (window.location && window.location.pathname ? String(window.location.pathname) : '');
                    var path = rawPath.toLowerCase().replace(/\/+${'$'}/, '');
                    if (!path) return false;
                    // Match only explicit observed IServ timetable routes, never substrings.
                    return path === '/iserv/timetable' ||
                        path === '/iserv/dsa-timetable/timetable' ||
                        path === '/iserv/plan' ||
                        path === '/iserv/vertretungsplan' ||
                        path === '/iserv/stundenplan';
                } catch (e) {
                    return false;
                }
            }
            /* ISP_TIMETABLE_PATH_END */

            function cleanupTimetableUi() {
                var docsToClean = getAllDocs(document);
                for (var i = 0; i < docsToClean.length; i++) {
                    unmarkAll(docsToClean[i]);
                    injectStyles(docsToClean[i], false);
                }
                var oldBanner = document.getElementById('isp-banner');
                if (oldBanner) oldBanner.remove();
                if (document.body) document.body.classList.remove('isp-has-banner');
            }

            function getAllDocs(rootDoc) {
                var docs = [rootDoc];
                try {
                    var iframes = rootDoc.querySelectorAll('iframe, frame');
                    for (var i = 0; i < iframes.length; i++) {
                        try {
                            var frame = iframes[i];
                            if (!STATE.hookedFrames.has(frame)) {
                                STATE.hookedFrames.add(frame);
                                frame.addEventListener('load', function() {
                                    setTimeout(function() { STATE.runAll(); }, 250);
                                    setTimeout(function() { STATE.runAll(); }, 1000);
                                });
                            }
                            var fdoc = frame.contentDocument || (frame.contentWindow && frame.contentWindow.document);
                            if (fdoc && docs.indexOf(fdoc) === -1) {
                                var children = getAllDocs(fdoc);
                                for (var j = 0; j < children.length; j++) {
                                    if (docs.indexOf(children[j]) === -1) {
                                        docs.push(children[j]);
                                    }
                                }
                            }
                        } catch (err) {}
                    }
                } catch (e) {}
                return docs;
            }

            /**
             * Extracts clean text from a DOM element while preserving word boundaries across
             * <br>, inline tags like <span>12</span><span>F</span><span>2.10</span>, and blocks.
             */
            function getCleanText(el) {
                if (!el) return '';
                var parts = [];
                function walk(node) {
                    if (!node) return;
                    if (node.nodeType === 3) {
                        var t = node.nodeValue;
                        if (t) parts.push(t);
                    } else if (node.nodeType === 1) {
                        var tag = node.tagName;
                        if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT') return;
                        if (node.classList && node.classList.contains('isp-badge')) return;
                        if (tag === 'BR' || tag === 'HR') {
                            parts.push(' ');
                            return;
                        }
                        var isInlineSep = (tag === 'SPAN' || tag === 'DIV' || tag === 'P' ||
                                           tag === 'TD' || tag === 'TH' || tag === 'LI' ||
                                           tag === 'A' || tag === 'B' || tag === 'STRONG');
                        if (isInlineSep) parts.push(' ');
                        for (var i = 0; i < node.childNodes.length; i++) {
                            walk(node.childNodes[i]);
                        }
                        if (isInlineSep) parts.push(' ');
                    }
                }
                walk(el);
                return parts.join('').replace(/\s+/g, ' ').trim();
            }

            function getCleanTextExcluding(el, ignoreEl) {
                if (!el) return '';
                if (!ignoreEl) return getCleanText(el);
                var parts = [];
                function walk(node) {
                    if (!node || node === ignoreEl) return;
                    if (node.nodeType === 3) {
                        var t = node.nodeValue;
                        if (t) parts.push(t);
                    } else if (node.nodeType === 1) {
                        var tag = node.tagName;
                        if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT') return;
                        if (node.classList && node.classList.contains('isp-badge')) return;
                        if (tag === 'BR' || tag === 'HR') {
                            parts.push(' ');
                            return;
                        }
                        var isInlineSep = (tag === 'SPAN' || tag === 'DIV' || tag === 'P' ||
                                           tag === 'TD' || tag === 'TH' || tag === 'LI' ||
                                           tag === 'A' || tag === 'B' || tag === 'STRONG');
                        if (isInlineSep) parts.push(' ');
                        for (var i = 0; i < node.childNodes.length; i++) {
                            walk(node.childNodes[i]);
                        }
                        if (isInlineSep) parts.push(' ');
                    }
                }
                walk(el);
                return parts.join('').replace(/\s+/g, ' ').trim();
            }
            function buildCssString(darkMode, hideNav, isPlanPage) {
                var isTimetableUrl = window.location.pathname.indexOf('/timetable') !== -1;
                var css = `
                    .isp-hide { display: none !important; }

                    .isp-hidden-slot {
                        background: rgba(128, 128, 128, 0.04) !important;
                        border: 1px dashed rgba(140, 140, 140, 0.22) !important;
                        min-height: 22px !important;
                    }
                    .isp-hidden-slot > *:not(.isp-match):not(.isp-slot-keep),
                    .isp-hidden-slot .isp-hide {
                        display: none !important;
                    }

                    /* Matched lesson cards */
                    tr.isp-match { display: table-row !important; }
                    table.isp-match { display: table !important; border-radius: 8px !important; overflow: hidden !important; }
                    div.isp-match, p.isp-match, span.isp-match, a.isp-match, li.isp-match {
                        display: block !important;
                        border-radius: 8px !important;
                        padding: 6px 9px !important;
                        margin: 3px 0 !important;
                        box-shadow: 0 2px 6px rgba(0,0,0,0.12) !important;
                        font-weight: 600 !important;
                        line-height: 1.3 !important;
                    }

                    .isp-normal, .isp-normal td {
                        background: #dcfce7 !important;
                        border-left: 5px solid #16a34a !important;
                        color: #14532d !important;
                    }
                    .isp-normal * {
                        color: #14532d !important;
                        text-shadow: none !important;
                    }

                    .isp-cancelled, .isp-cancelled td {
                        background: #fee2e2 !important;
                        border-left: 6px solid #dc2626 !important;
                        box-shadow: 0 0 0 1px #fca5a5 !important;
                    }
                    .isp-cancelled, .isp-cancelled * {
                        color: #991b1b !important;
                        text-decoration: line-through !important;
                        text-shadow: none !important;
                    }
                    .isp-cancelled .isp-badge {
                        text-decoration: none !important;
                        display: inline-block !important;
                        background: #dc2626 !important;
                        color: #ffffff !important;
                        font-weight: 800 !important;
                        font-size: 10px !important;
                        padding: 2px 6px !important;
                        border-radius: 4px !important;
                        margin-left: 5px !important;
                        letter-spacing: 0.4px !important;
                    }

                    .isp-substitution, .isp-substitution td {
                        background: #fef3c7 !important;
                        border-left: 5px solid #d97706 !important;
                    }
                    .isp-substitution, .isp-substitution * {
                        color: #78350f !important;
                        text-shadow: none !important;
                    }
                    .isp-substitution .isp-badge {
                        display: inline-block !important;
                        background: #d97706 !important;
                        color: #ffffff !important;
                        font-weight: 800 !important;
                        font-size: 10px !important;
                        padding: 2px 6px !important;
                        border-radius: 4px !important;
                        margin-left: 5px !important;
                    }

                    .isp-eva, .isp-eva td {
                        background: #dbeafe !important;
                        border-left: 5px solid #2563eb !important;
                    }
                    .isp-eva, .isp-eva * {
                        color: #1e3a8a !important;
                        text-shadow: none !important;
                    }
                    .isp-eva .isp-badge {
                        display: inline-block !important;
                        background: #2563eb !important;
                        color: #ffffff !important;
                        font-weight: 800 !important;
                        font-size: 10px !important;
                        padding: 2px 6px !important;
                        border-radius: 4px !important;
                        margin-left: 5px !important;
                    }

                    .isp-room-change, .isp-room-change td,
                    .isp-shifted, .isp-shifted td {
                        background: #f3e8ff !important;
                        border-left: 5px solid #7c3aed !important;
                    }
                    .isp-room-change *, .isp-shifted * {
                        color: #4c1d95 !important;
                        text-shadow: none !important;
                    }
                    .isp-room-change .isp-badge, .isp-shifted .isp-badge {
                        display: inline-block !important;
                        background: #7c3aed !important;
                        color: #ffffff !important;
                        font-weight: 800 !important;
                        font-size: 10px !important;
                        padding: 2px 6px !important;
                        border-radius: 4px !important;
                        margin-left: 5px !important;
                    }

                    /* Clean mobile table presentation */
                    table.isp-grid-table {
                        width: 100% !important;
                        border-collapse: separate !important;
                        border-spacing: 3px !important;
                        table-layout: auto !important;
                    }
                    table.isp-grid-table th,
                    table.isp-grid-table td {
                        vertical-align: top !important;
                        padding: 4px !important;
                        border-radius: 6px !important;
                    }

                    #isp-banner {
                        position: fixed;
                        top: 0; left: 0; right: 0;
                        z-index: 2147483647;
                        padding: 8px 12px;
                        font-family: Inter, system-ui, -apple-system, sans-serif;
                        font-size: 12.5px;
                        font-weight: 700;
                        letter-spacing: 0.15px;
                        text-align: center;
                        box-shadow: 0 2px 8px rgba(0,0,0,0.22);
                        cursor: pointer;
                    }
                    #isp-banner.ok   { background: #16a34a; color: #ffffff; }
                    #isp-banner.warn { background: #dc2626; color: #ffffff; }
                    #isp-banner.info { background: #2563eb; color: #ffffff; }

                    body.isp-has-banner { padding-top: 38px !important; }
                `;

                if (darkMode) {
                    css += `
                        html, body, #wrapper, .content, .page-content, main,
                        .container, .container-fluid, #page-content-wrapper,
                        .panel-body, .box-body, .mon_head, .mon_title {
                            background-color: #0b0f17 !important;
                            color: #f1f5f9 !important;
                        }
                        .navbar, .sidebar, nav, .nav, header, .header,
                        #sidebar-wrapper, .sidebar-nav, aside,
                        .breadcrumb, .panel-heading, .box-header {
                            background-color: #111827 !important;
                            color: #f1f5f9 !important;
                            border-color: #334155 !important;
                        }
                        table, .table, .mon_list {
                            background-color: #111827 !important;
                            color: #f1f5f9 !important;
                            border-color: #334155 !important;
                        }
                        th, tr.mon_head, th.inline_header {
                            background-color: #1e293b !important;
                            color: #f8fafc !important;
                            border-color: #334155 !important;
                        }
                        td:not(.isp-normal):not(.isp-cancelled):not(.isp-substitution):not(.isp-eva):not(.isp-room-change):not(.isp-shifted) {
                            background-color: #111827 !important;
                            color: #cbd5e1 !important;
                            border-color: #334155 !important;
                        }
                        .isp-hidden-slot {
                            background: rgba(148, 163, 184, 0.04) !important;
                            border: 1px dashed rgba(148, 163, 184, 0.16) !important;
                        }
                        a:not(#isp-banner a):not(.isp-match a) { color: #60a5fa !important; }
                        .card, .panel, .well, .alert, .box {
                            background-color: #111827 !important;
                            color: #f1f5f9 !important;
                            border-color: #334155 !important;
                        }
                        .btn-default, .btn-light {
                            background-color: #1e293b !important;
                            color: #f8fafc !important;
                            border-color: #334155 !important;
                        }
                        .isp-normal, .isp-normal td {
                            background: #064e3b !important;
                            border-left: 5px solid #34d399 !important;
                            color: #ecfdf5 !important;
                        }
                        .isp-normal * { color: #ecfdf5 !important; }
                        .isp-cancelled, .isp-cancelled td {
                            background: #450a0a !important;
                            border-left: 6px solid #f87171 !important;
                            box-shadow: 0 0 0 1px #991b1b !important;
                        }
                        .isp-cancelled, .isp-cancelled * { color: #fecaca !important; }
                        .isp-cancelled .isp-badge { background: #ef4444 !important; color: #ffffff !important; }
                        .isp-substitution, .isp-substitution td {
                            background: #451a03 !important;
                            border-left: 5px solid #fbbf24 !important;
                        }
                        .isp-substitution, .isp-substitution * { color: #fef3c7 !important; }
                        .isp-eva, .isp-eva td {
                            background: #172554 !important;
                            border-left: 5px solid #60a5fa !important;
                        }
                        .isp-eva, .isp-eva * { color: #dbeafe !important; }
                        .isp-room-change, .isp-room-change td,
                        .isp-shifted, .isp-shifted td {
                            background: #2e1065 !important;
                            border-left: 5px solid #a78bfa !important;
                        }
                        .isp-room-change *, .isp-shifted * { color: #ede9fe !important; }
                    `;
                }

                if (isTimetableUrl) {
                    css += `
                        #topbar, #sidebar-wrapper, .sidebar, .sidebar-nav, .breadcrumb, footer, .footer {
                            display: none !important;
                        }
                        #wrapper {
                            padding-left: 0 !important;
                            margin-left: 0 !important;
                        }
                        #page-content-wrapper, #content, .content, main, .page-content {
                            margin-left: 0 !important;
                            padding-left: 4px !important;
                            padding-right: 4px !important;
                            padding-top: 4px !important;
                            width: 100% !important;
                            max-width: 100% !important;
                        }
                        #timetable-filters {
                            display: flex !important;
                            flex-wrap: nowrap !important;
                            align-items: center !important;
                            gap: 4px !important;
                            overflow-x: auto !important;
                            margin-bottom: 6px !important;
                        }
                        #timetable-filter-toggle {
                            flex: 0 0 auto !important;
                            padding: 4px 8px !important;
                            font-size: 11px !important;
                            line-height: 1.2 !important;
                            white-space: nowrap !important;
                        }
                        #timetable-selector {
                            float: none !important;
                            display: flex !important;
                            flex-wrap: nowrap !important;
                            flex: 1 1 auto !important;
                            gap: 3px !important;
                        }
                        #timetable-selector > .btn,
                        #timetable-selector > label {
                            flex: 1 1 auto !important;
                            padding: 4px 6px !important;
                            font-size: 11px !important;
                            line-height: 1.2 !important;
                            white-space: nowrap !important;
                            overflow: hidden !important;
                            text-overflow: ellipsis !important;
                            float: none !important;
                        }
                    `;
                }

                return css;
            }

            function injectStyles(doc, isPlanPage) {
                try {
                    if (!doc) return;
                    var nextCss = buildCssString(STATE.config.darkMode, STATE.config.hideNav, isPlanPage);
                    var TargetWin = doc.defaultView || window;
                    if (TargetWin && typeof TargetWin.CSSStyleSheet === 'function' && 'adoptedStyleSheets' in doc) {
                        var sheet = STATE.sheets && STATE.sheets.get(doc);
                        if (!sheet) {
                            sheet = new TargetWin.CSSStyleSheet();
                            sheet.replaceSync(nextCss);
                            var cur = Array.prototype.slice.call(doc.adoptedStyleSheets || []);
                            cur.push(sheet);
                            doc.adoptedStyleSheets = cur;
                            if (!STATE.sheets) STATE.sheets = new WeakMap();
                            STATE.sheets.set(doc, sheet);
                            STATE.sheetTexts = STATE.sheetTexts || new WeakMap();
                            STATE.sheetTexts.set(doc, nextCss);
                        } else if (STATE.sheetTexts && STATE.sheetTexts.get(doc) !== nextCss) {
                            sheet.replaceSync(nextCss);
                            STATE.sheetTexts.set(doc, nextCss);
                        }
                        return;
                    }
                    // Fallback for older WebViews without Constructable Stylesheets
                    if (!doc.head) return;
                    var existing = doc.getElementById('isp-styles');
                    if (!existing) {
                        var styleEl = doc.createElement('style');
                        styleEl.id = 'isp-styles';
                        styleEl.textContent = nextCss;
                        doc.head.appendChild(styleEl);
                    } else if (existing.textContent !== nextCss) {
                        existing.textContent = nextCss;
                    }
                } catch (e) {}
            }

            /* ── Canonical Subject Normalizer & Matcher ─────────────────────────── */
            function canonicalizeBase(base) {
                if (/^(m|mat|math|mathe|mathematik)$/.test(base)) return 'm';
                if (/^(d|deu|deutsch)$/.test(base)) return 'd';
                if (/^(e|eng|engl|englisch)$/.test(base)) return 'e';
                if (/^(f|franz|französisch|franzoesisch)$/.test(base)) return 'f';
                if (/^(l|lat|latein)$/.test(base)) return 'l';
                if (/^(spa|span|spanisch)$/.test(base)) return 'spa';
                if (/^(ph|phy|phys|physik)$/.test(base)) return 'ph';
                if (/^(ch|che|chem|chemie)$/.test(base)) return 'ch';
                if (/^(bio|biol|biologie)$/.test(base)) return 'bio';
                if (/^(g|ges|gesch|geschichte)$/.test(base)) return 'g';
                if (/^(gk|gem|gemeinschaftskunde|pol|politik)$/.test(base)) return 'gk';
                if (/^(geo|ek|erd|erdkunde|geographie)$/.test(base)) return 'geo';
                if (/^(bk|ku|kunst|bildendekunst)$/.test(base)) return 'bk';
                if (/^(mu|mus|musik)$/.test(base)) return 'mu';
                if (/^(s|sp|spo|sport)$/.test(base)) return 'spo';
                if (/^(et|eth|ethik)$/.test(base)) return 'eth';
                if (/^(re|ev|evr|rk|rkr|rel|religion)$/.test(base)) return 'rel';
                if (/^(inf|info|informatik)$/.test(base)) return 'inf';
                if (/^(nwt)$/.test(base)) return 'nwt';
                if (/^(wbs|wir|wipö|wirtschaft)$/.test(base)) return 'wir';
                if (/^(ast|astro|astronomie)$/.test(base)) return 'ast';
                if (/^(psy|psych|psychologie)$/.test(base)) return 'psy';
                if (/^(lit|literatur)$/.test(base)) return 'lit';
                if (/^(phil|philosophie)$/.test(base)) return 'phil';
                return base;
            }

            function normalizeCourseToken(str) {
                if (!str) return { raw: '', base: '', num: '', suffix: '' };
                var s = str.trim().toLowerCase()
                    .replace(/[-_.\/]/g, '');

                // Strip leading school grade prefix like "12m3" -> "m3", "11ph" -> "ph", "k2d1" -> "d1"
                s = s.replace(/^(?:10|11|12|13|[jkq][12]|ef)([a-zäöüß]+)/i, '${'$'}1');

                var m = s.match(/^([a-zäöüß]+?)(\d+)?$/i);
                if (!m) return { raw: s, base: s, num: '', suffix: '' };
                var base = m[1];
                var num = m[2] || '';
                return { raw: s, base: canonicalizeBase(base), num: num };
            }

            function tokenizeCandidateText(text) {
                if (!text) return [];
                var cleaned = text
                    // Remove absent markers: (f), (fehlt), etc.
                    .replace(/\([a-z]\)/gi, ' ')
                    .replace(/\b(fehlt|entfall|ausfall|fällt aus|faellt aus|entfällt|abwesend)\b/gi, ' ')
                    // Remove room codes like 2.10, 1.04, 0.05, R2.10 (even when glued like "F2.10") BEFORE digit matching
                    .replace(/(^|[^0-9])[rR]?\d{1,2}\.\d{2}[a-z]?(?=[^0-9]|${'$'})/gi, '${'$'}1 ')
                    // Remove time spans like 07:55 - 08:40
                    .replace(/\b\d{1,2}:\d{2}\b/g, ' ')
                    .replace(/[,;()\[\]|]/g, ' ')
                    .trim();

                // Split on whitespace and hyphens/slashes while also preserving whole chunks
                var rawParts = cleaned.split(/\s+/);
                var tokens = [];
                for (var i = 0; i < rawParts.length; i++) {
                    var part = rawParts[i];
                    if (!part) continue;
                    // Also handle split letter+digit pairs like "E" + "1" or "M" + "3"
                    if (i + 1 < rawParts.length &&
                        /^[a-zäöüß]{1,5}${'$'}/i.test(part) &&
                        /^\d${'$'}/.test(rawParts[i + 1])) {
                        tokens.push(part + rawParts[i + 1]);
                    }
                    // Handle grade-prefixed tokens like "12F", "12M3", "12-M3", "12/ph1"
                    var sub = part.split(/[-/]+/);
                    for (var s = 0; s < sub.length; s++) {
                        if (!sub[s]) continue;
                        tokens.push(sub[s]);
                        var gm = sub[s].match(/^(?:10|11|12|13|[jkq][12]|ef)([a-zäöüß]+\d*)${'$'}/i);
                        if (gm && gm[1]) tokens.push(gm[1]);
                    }
                }
                return tokens;
            }

            function checkSubjectMatch(candidateToken, courseInput) {
                if (!candidateToken || !courseInput) return false;
                // Ignore pure numbers (grade 12, period 1, etc.)
                if (/^\d+${'$'}/.test(candidateToken.trim())) return false;

                var cTrim = candidateToken.trim();
                var uTrim = courseInput.trim();
                if (!cTrim || !uTrim) return false;

                // Enforce Leistungsfach (UPPERCASE, e.g. E1/M3/PH/EK) vs Basisfach (lowercase, e.g. e1/e 1/ph/d3)
                var cLetters = cTrim.replace(/[^a-zäöüß]/gi, '');
                var uLetters = uTrim.replace(/[^a-zäöüß]/gi, '');
                if (cLetters.length > 0 && uLetters.length > 0) {
                    var cAllUpper = (cLetters === cLetters.toUpperCase());
                    var cAllLower = (cLetters === cLetters.toLowerCase());
                    var uAllUpper = (uLetters === uLetters.toUpperCase());
                    var uAllLower = (uLetters === uLetters.toLowerCase());
                    if ((uAllUpper || uAllLower) && (cAllUpper || cAllLower)) {
                        if (uAllUpper !== cAllUpper) return false;
                    }
                }

                var cRaw = cTrim.toLowerCase();
                var uRaw = uTrim.toLowerCase();

                if (cRaw === uRaw) return true;

                // Handle compound course names like "spo_j" or "12 M3" or "e 1"
                var uClean = uRaw.replace(/[-_\s]+/g, '');
                var cClean = cRaw.replace(/[-_\s]+/g, '');
                if (cClean === uClean) return true;

                var cNorm = normalizeCourseToken(candidateToken);
                var uNorm = normalizeCourseToken(courseInput);

                if (!cNorm.base || !uNorm.base || /^\d+${'$'}/.test(cNorm.base)) return false;
                if (cNorm.base !== uNorm.base) return false;

                // Strict course-number matching:
                // - If user entered "M3", only match course number "3" (not M1, M2, M)
                // - If user entered "ph" (no number), only match "ph" with no number (not ph1, ph2)
                if (uNorm.num) {
                    return cNorm.num === uNorm.num;
                }
                return cNorm.num === '';
            }

            var matchCountsByCourse = {};

            function parseUserCourseEntry(courseStr) {
                var s = (courseStr || '').trim();
                if (!s) return { subjectPart: '', teacherPart: '' };

                // Extract teacher in parentheses like "s3 (Mr)" or "M3 (Km)"
                var paren = s.match(/^(.+?)\s*\(([^)]+)\)\s*${'$'}/);
                if (paren) {
                    var sub1 = paren[1].trim().replace(/^(?:10|11|12|13|[jkq][12]|ef)\s+/i, '');
                    return { subjectPart: sub1, teacherPart: paren[2].trim() };
                }

                // Strip leading grade prefix like "12 E1" or "12 s3 Mr"
                var cleaned = s.replace(/^(?:10|11|12|13|[jkq][12]|ef)\s+/i, '');
                var parts = cleaned.split(/\s+/);
                if (parts.length >= 2) {
                    // Check if second part is a course number (like "e 1" or "E 1") -> keep together as subject!
                    if (/^\d${'$'}/.test(parts[1])) {
                        var subJoined = parts[0] + parts[1];
                        var restTeacher = parts.slice(2).join(' ').trim();
                        return { subjectPart: subJoined, teacherPart: restTeacher };
                    }
                    // Otherwise first token is subject ("s3"), remaining tokens are teacher ("Mr" / "Hr")
                    return { subjectPart: parts[0], teacherPart: parts.slice(1).join(' ').trim() };
                }
                return { subjectPart: cleaned, teacherPart: '' };
            }

            function extractTeacherFromElement(el) {
                try {
                    if (!el || !el.querySelectorAll) return '';
                    var tEls = el.querySelectorAll('.teacher, .substitutionTeacher, [class*="teacher"]:not(.missing)');
                    for (var i = 0; i < tEls.length; i++) {
                        if (tEls[i].classList && tEls[i].classList.contains('missing')) continue;
                        var t = getCleanText(tEls[i]);
                        if (t && !/^\(\?+\)${'$'}/.test(t) && !/^\([a-z]\)${'$'}/i.test(t) && !/^-+${'$'}/.test(t)) {
                            t = t.replace(/^\(([^)]+)\)${'$'}/, '${'$'}1').trim();
                            if (t && !/^\?+${'$'}/.test(t)) return t;
                        }
                    }
                    var titleAttr = el.getAttribute && el.getAttribute('title');
                    if (titleAttr && titleAttr.trim()) {
                        return '';
                    }
                } catch (e) {}
                return '';
            }

            function textMatchesUserCourses(text, cardTeacher, rawTextForTeacherFallback) {
                var courses = STATE.config.courses;
                if (!courses || courses.length === 0 || !text || text.length < 1) return false;
                var tokens = tokenizeCandidateText(text);
                if (tokens.length === 0) return false;

                var matchedAny = false;
                courses.forEach(function(course) {
                    var parsed = parseUserCourseEntry(course);
                    if (!parsed.subjectPart) return;

                    var hitTok = null;
                    for (var ti = 0; ti < tokens.length; ti++) {
                        if (checkSubjectMatch(tokens[ti], parsed.subjectPart)) {
                            hitTok = tokens[ti];
                            break;
                        }
                    }
                    if (hitTok !== null) {
                        if (parsed.teacherPart) {
                            var wantT = parsed.teacherPart.toLowerCase();
                            var actualT = (cardTeacher || '').toLowerCase();
                            if (actualT) {
                                // Card explicitly renders a real teacher: require teacher match!
                                if (actualT !== wantT && actualT.indexOf(wantT) === -1) {
                                    return;
                                }
                            } else if (rawTextForTeacherFallback) {
                                // Only fail if another distinct teacher abbreviation is explicitly present
                                // while still allowing teacherless student cards ("12 s3 SH1") to match
                            }
                        }
                        matchedAny = true;
                        matchCountsByCourse[course.trim()] = (matchCountsByCourse[course.trim()] || 0) + 1;
                    }
                });
                return matchedAny;
            }

            /**
             * Matches a lesson card element accurately:
             * If structured `.subject` / `.substitutionSubject` spans exist (standard IServ timetable),
             * match strictly against those subject nodes so teacher/room tokens never cause false hits.
             */
            function itemMatchesUserCourses(el, fullCleanText) {
                var cardTeacher = extractTeacherFromElement(el);
                try {
                    if (el && el.querySelectorAll) {
                        var subEls = el.querySelectorAll('.subject, .substitutionSubject');
                        if (subEls.length > 0) {
                            for (var i = 0; i < subEls.length; i++) {
                                var subText = getCleanText(subEls[i]);
                                if (subText && textMatchesUserCourses(subText, cardTeacher, fullCleanText)) {
                                    return true;
                                }
                            }
                            return false;
                        }
                    }
                } catch (e) {}
                return textMatchesUserCourses(fullCleanText, cardTeacher, fullCleanText);
            }

            /* ── Discovered Courses Collector (for Live Autocomplete) ────────── */
            var discoveredSet = {};
            var richDiscoveredMap = {};

            function collectRichCourseCard(el) {
                try {
                    if (!el || !el.querySelector) return;
                    var subEl = el.querySelector('.subject, .substitutionSubject');
                    if (!subEl) return;
                    var sub = getCleanText(subEl).replace(/\s+/g, ' ').trim();
                    if (!sub || sub.length > 15) return;
                    var teacher = extractTeacherFromElement(el);
                    var room = extractRoomFromElement(el, '');
                    // Also normalize "e 1" ->keep exact label "e 1" so user sees what IServ displays!
                    discoveredSet[sub] = true;
                    var key = sub + '|' + teacher;
                    if (!richDiscoveredMap[key]) {
                        richDiscoveredMap[key] = { subject: sub, teacher: teacher, roomsMap: {} };
                    }
                    if (room && !/^-+$/.test(room)) {
                        richDiscoveredMap[key].roomsMap[room] = true;
                    }
                } catch (e) {}
            }

            function collectDiscoveredSubjects(text) {
                var tokens = tokenizeCandidateText(text);
                for (var i = 0; i < tokens.length; i++) {
                    var t = tokens[i];
                    if (/^[a-zäöüß]{1,5}\d?${'$'}/i.test(t) &&
                        !/^(mo|di|mi|do|fr|sa|so|std|uhr|eva|ausf|vertr|raum|herr|frau)$/i.test(t)) {
                        discoveredSet[t] = true;
                        var key = t + '|';
                        if (!richDiscoveredMap[key]) {
                            richDiscoveredMap[key] = { subject: t, teacher: '', roomsMap: {} };
                        }
                    }
                }
            }

            function findMatchingUserCourses(el, cleanText) {
                var courses = STATE.config.courses;
                var matched = [];
                if (!courses || courses.length === 0 || !el) return matched;

                var cardTeacher = extractTeacherFromElement(el);
                var subTexts = [];
                try {
                    if (el.querySelectorAll) {
                        var subEls = el.querySelectorAll('.subject, .substitutionSubject');
                        for (var i = 0; i < subEls.length; i++) {
                            var st = getCleanText(subEls[i]);
                            if (st) subTexts.push(st);
                        }
                    }
                } catch (e) {}
                var candidates = subTexts.length > 0 ? subTexts : [cleanText || getCleanText(el)];

                courses.forEach(function(course) {
                    var parsed = parseUserCourseEntry(course);
                    if (!parsed.subjectPart) return;
                    var hit = false;
                    for (var ci = 0; ci < candidates.length && !hit; ci++) {
                        var tokens = tokenizeCandidateText(candidates[ci]);
                        for (var ti = 0; ti < tokens.length; ti++) {
                            if (checkSubjectMatch(tokens[ti], parsed.subjectPart)) {
                                if (parsed.teacherPart) {
                                    var wantT = parsed.teacherPart.toLowerCase();
                                    var actualT = (cardTeacher || '').toLowerCase();
                                    if (actualT && actualT !== wantT && actualT.indexOf(wantT) === -1) {
                                        continue;
                                    }
                                }
                                hit = true;
                                break;
                            }
                        }
                    }
                    if (hit) matched.push(course);
                });
                return matched;
            }

            function extractStructuredSubject(el) {
                try {
                    if (!el || !el.querySelectorAll) return '';
                    var subEls = el.querySelectorAll('.subject, .substitutionSubject');
                    var parts = [];
                    for (var i = 0; i < subEls.length; i++) {
                        var st = getCleanText(subEls[i]);
                        if (st && parts.indexOf(st) === -1) parts.push(st);
                    }
                    return parts.join(' ');
                } catch (e) {
                    return '';
                }
            }

            function getAnySameCourseReplacement(el) {
                try {
                    if (!el || !el.querySelector) return null;
                    var changeWrap = el.querySelector('.change-wrapper');
                    var legacyWrap = el.querySelector('.legacy-wrapper');
                    if (!changeWrap || !legacyWrap) return null;

                    var cSub = extractStructuredSubject(changeWrap) || getCleanText(changeWrap);
                    var lSub = extractStructuredSubject(legacyWrap) || getCleanText(legacyWrap);
                    if (!cSub || !lSub) return null;

                    var cTokens = tokenizeCandidateText(cSub);
                    var lTokens = tokenizeCandidateText(lSub);
                    for (var i = 0; i < cTokens.length; i++) {
                        for (var j = 0; j < lTokens.length; j++) {
                            if (checkSubjectMatch(cTokens[i], lTokens[j])) {
                                return { changeWrap: changeWrap, legacyWrap: legacyWrap };
                            }
                        }
                    }
                } catch (e) {}
                return null;
            }

            function getSameCourseReplacement(el) {
                try {
                    if (!el || !el.querySelector) return null;
                    var changeWrap = el.querySelector('.change-wrapper');
                    var legacyWrap = el.querySelector('.legacy-wrapper');
                    if (!changeWrap || !legacyWrap) return null;

                    var changeMatches = findMatchingUserCourses(changeWrap, getCleanText(changeWrap));
                    if (changeMatches.length === 0) return null;
                    var legacyMatches = findMatchingUserCourses(legacyWrap, getCleanText(legacyWrap));
                    if (legacyMatches.length === 0) return null;

                    for (var i = 0; i < changeMatches.length; i++) {
                        if (legacyMatches.indexOf(changeMatches[i]) !== -1) {
                            return { changeWrap: changeWrap, legacyWrap: legacyWrap };
                        }
                    }
                } catch (e) {}
                return null;
            }

            /* ── Status Detector ───────────────────────────────────────────────── */
            function hasLineThrough(el, ignoreEl) {
                try {
                    if (!el) return false;
                    if (ignoreEl && (el === ignoreEl || (ignoreEl.contains && ignoreEl.contains(el)))) {
                        return false;
                    }
                    if (!ignoreEl && el.querySelector && el.querySelector('s, del, strike')) return true;
                    var st = window.getComputedStyle(el);
                    if (st && st.textDecorationLine && st.textDecorationLine.indexOf('line-through') !== -1) {
                        return true;
                    }
                    var children = el.querySelectorAll ? el.querySelectorAll('*') : [];
                    for (var i = 0; i < Math.min(children.length, 30); i++) {
                        var child = children[i];
                        if (ignoreEl && (child === ignoreEl || (ignoreEl.contains && ignoreEl.contains(child)))) {
                            continue;
                        }
                        if (child.tagName === 'S' || child.tagName === 'DEL' || child.tagName === 'STRIKE') {
                            return true;
                        }
                        var cst = window.getComputedStyle(child);
                        if (cst && cst.textDecorationLine && cst.textDecorationLine.indexOf('line-through') !== -1) {
                            return true;
                        }
                    }
                } catch (e) {}
                return false;
            }

            function isPureRaumvertretung(el) {
                try {
                    if (!el || !el.querySelector) return false;
                    var ctEl = el.querySelector('.changetype');
                    if (!ctEl) return false;
                    var ct = getCleanText(ctEl).toLowerCase().trim();
                    if (!/\braumvertretung\b/.test(ct)) return false;
                    var rest = ct.replace(/\braumvertretung\b/g, '').replace(/\bneu\b/g, '').replace(/[,;\s]+/g, '');
                    return rest === '';
                } catch (e) {}
                return false;
            }

            function getStatus(el, cleanText, replacement) {
                var ignoreEl = replacement ? replacement.legacyWrap : null;
                var text = (ignoreEl ? getCleanTextExcluding(el, ignoreEl) : (cleanText || getCleanText(el))).toLowerCase();
                var cls = (el && typeof el.className === 'string') ? el.className.toLowerCase() : '';

                if (cls.indexOf('cancel') !== -1 || cls.indexOf('entfall') !== -1 || cls.indexOf('ausfall') !== -1 || hasLineThrough(el, ignoreEl)) {
                    return 'cancelled';
                }

                for (var i = 0; i < CANCEL_KW.length; i++) {
                    if (text.indexOf(CANCEL_KW[i]) !== -1) return 'cancelled';
                }
                if (replacement && isPureRaumvertretung(el)) {
                    for (var e0 = 0; e0 < EVA_KW.length; e0++) {
                        if (text.indexOf(EVA_KW[e0]) !== -1) return 'eva';
                    }
                    for (var v0 = 0; v0 < SHIFT_KW.length; v0++) {
                        if (text.indexOf(SHIFT_KW[v0]) !== -1) return 'shifted';
                    }
                    return 'normal';
                }
                for (var s = 0; s < SUBST_KW.length; s++) {
                    if (text.indexOf(SUBST_KW[s]) !== -1) return 'substitution';
                }
                for (var e = 0; e < EVA_KW.length; e++) {
                    if (text.indexOf(EVA_KW[e]) !== -1) return 'eva';
                }
                for (var r = 0; r < ROOM_KW.length; r++) {
                    if (text.indexOf(ROOM_KW[r]) !== -1) return 'room-change';
                }
                for (var v = 0; v < SHIFT_KW.length; v++) {
                    if (text.indexOf(SHIFT_KW[v]) !== -1) return 'shifted';
                }
                if (replacement) {
                    return 'substitution';
                }
                return 'normal';
            }

            /* ISP_VISIBILITY_HELPERS_START */
            var ISP_DISPLAY_SAVED_ATTR = 'data-isp-display-saved';
            var ISP_DISPLAY_VALUE_ATTR = 'data-isp-orig-display';
            var ISP_DISPLAY_PRIORITY_ATTR = 'data-isp-orig-display-priority';

            function hasSavedInlineDisplay(el) {
                try {
                    return !!(el && el.getAttribute && el.getAttribute(ISP_DISPLAY_SAVED_ATTR) === '1');
                } catch (e) {
                    return false;
                }
            }

            function saveInlineDisplay(el) {
                if (!el || !el.getAttribute || hasSavedInlineDisplay(el)) return;
                var value = '';
                var priority = '';
                try {
                    value = el.style ? (el.style.getPropertyValue('display') || '') : '';
                    priority = el.style ? (el.style.getPropertyPriority('display') || '') : '';
                } catch (e) {}
                try {
                    if (el.setAttribute) {
                        el.setAttribute(ISP_DISPLAY_VALUE_ATTR, value);
                        el.setAttribute(ISP_DISPLAY_PRIORITY_ATTR, priority);
                        el.setAttribute(ISP_DISPLAY_SAVED_ATTR, '1');
                    }
                } catch (e) {}
            }

            function restoreInlineDisplay(el) {
                if (!el || !el.getAttribute || !hasSavedInlineDisplay(el)) return;
                try {
                    var value = el.getAttribute(ISP_DISPLAY_VALUE_ATTR) || '';
                    var priority = el.getAttribute(ISP_DISPLAY_PRIORITY_ATTR) || '';
                    if (el.style) {
                        if (value) el.style.setProperty('display', value, priority);
                        else el.style.removeProperty('display');
                    }
                } catch (e) {}
                try {
                    if (el.removeAttribute) {
                        el.removeAttribute(ISP_DISPLAY_VALUE_ATTR);
                        el.removeAttribute(ISP_DISPLAY_PRIORITY_ATTR);
                        el.removeAttribute(ISP_DISPLAY_SAVED_ATTR);
                    }
                } catch (e) {}
            }

            function restoreHiddenElement(el) {
                if (!el) return;
                restoreInlineDisplay(el);
                try { if (el.classList) el.classList.remove('isp-hide'); } catch (e) {}
            }

            function markHidden(el) {
                if (!el) return;
                try { el.classList.add('isp-hide'); } catch (e) {}
                // .isp-hide hides normal elements through the SurfSkin stylesheet without touching inline styles.
                // Only override inline display when an existing inline !important declaration would win.
                var inlinePriority = '';
                try {
                    inlinePriority = el.style ? (el.style.getPropertyPriority('display') || '') : '';
                } catch (e) {}
                if (inlinePriority === 'important') {
                    saveInlineDisplay(el);
                    try { if (el.style) el.style.setProperty('display', 'none', 'important'); } catch (e) {}
                }
            }

            function markVisibleMatch(el, status) {
                if (!el) return;
                restoreHiddenElement(el);
                try {
                    el.classList.add('isp-match');
                    el.classList.add('isp-' + status);
                } catch (e) {}
            }

            function unmarkAll(doc) {
                doc.querySelectorAll('.isp-hide, [data-isp-display-saved="1"]').forEach(function(el) {
                    restoreHiddenElement(el);
                });
                doc.querySelectorAll('.isp-hidden-slot, .isp-match, .isp-normal, .isp-cancelled, .isp-substitution, .isp-eva, .isp-room-change, .isp-shifted').forEach(function(el) {
                    el.classList.remove('isp-hidden-slot', 'isp-match', 'isp-normal', 'isp-cancelled', 'isp-substitution', 'isp-eva', 'isp-room-change', 'isp-shifted');
                });
                doc.querySelectorAll('table.isp-grid-table').forEach(function(t) {
                    t.classList.remove('isp-grid-table');
                });
                doc.querySelectorAll('.isp-badge').forEach(function(b) { b.remove(); });
            }
            /* ISP_VISIBILITY_HELPERS_END */

            function addStatusBadge(el, status) {
                try {
                    if (!el || status === 'normal' || el.querySelector('.isp-badge')) return;
                    var badge = el.ownerDocument.createElement('span');
                    badge.className = 'isp-badge';
                    if (status === 'cancelled') badge.textContent = 'AUSFALL';
                    else if (status === 'substitution') badge.textContent = 'VERTRETUNG';
                    else if (status === 'eva') badge.textContent = 'EVA';
                    else if (status === 'room-change') badge.textContent = 'RAUM';
                    else if (status === 'shifted') badge.textContent = 'VERLEGT';

                    if (badge.textContent) {
                        var target = el.querySelector('td:last-child') || el;
                        target.appendChild(badge);
                    }
                } catch (e) {}
            }

            /* ── Date / Week Extractor ─────────────────────────────────────────── */
            function extractPlanDate(allDocs) {
                for (var d = 0; d < allDocs.length; d++) {
                    var doc = allDocs[d];
                    var titles = doc.querySelectorAll('.mon_title, .mon_head, th.inline_header, .page-title, h1, h2, h3, [class*="date"], [class*="title"], caption');
                    for (var i = 0; i < titles.length; i++) {
                        var txt = getCleanText(titles[i]);
                        var dMatch = txt.match(/(\b(Montag|Dienstag|Mittwoch|Donnerstag|Freitag|Samstag|Sonntag)\b[,\s]*)?(\d{1,2}\.\d{1,2}(?:\.\d{2,4})?)/i);
                        if (dMatch) {
                            var dayName = dMatch[2] || '';
                            var dateNum = dMatch[3] || '';
                            return (dayName ? dayName + ', ' : '') + dateNum;
                        }
                        var kwMatch = txt.match(/\b(Woche\s*[A-Z0-9]+|KW\s*\d+)\b/i);
                        if (kwMatch) return kwMatch[1];
                    }

                    var activeBtns = doc.querySelectorAll('.active, [aria-pressed="true"], [selected], .current, input[type="date"], select[name*="date"]');
                    for (var b = 0; b < activeBtns.length; b++) {
                        var bTxt = (activeBtns[b].value || getCleanText(activeBtns[b])).trim();
                        if (/diese woche|nächste woche|heute|morgen|montag|dienstag|mittwoch|donnerstag|freitag|\d{1,2}\.\d{1,2}/i.test(bTxt)) {
                            return bTxt;
                        }
                    }
                }
                return '';
            }

            /* ── Table Type Helpers ────────────────────────────────────────────── */
            var WEEKDAY_RE = /\b(mo|di|mi|do|fr|sa|so|montag|dienstag|mittwoch|donnerstag|freitag)\b/i;

            function isWeekdayHeaderRow(tr) {
                var cells = tr.querySelectorAll('th, td');
                if (cells.length < 2) return false;
                var hits = 0;
                for (var i = 0; i < cells.length; i++) {
                    var t = getCleanText(cells[i]).toLowerCase();
                    if (WEEKDAY_RE.test(t) && t.length < 30) hits++;
                }
                return hits >= 2;
            }

            function isPeriodOrTimeCell(td, colIdx) {
                if (td.tagName === 'TH') return true;
                var txt = getCleanText(td);
                if (!txt) return colIdx === 0;
                if (colIdx === 0 && txt.length <= 35) {
                    // Matches "1", "1.", "1. Stunde", "1 07:55 - 08:40", "07:55 - 08:40", "1/2"
                    if (/^\s*(\d{1,2}\.?\s*(?:stunde|std\.?)?\s*)?(?:[-/]\s*\d{1,2}\.?\s*)?(?:\d{1,2}[:.]\d{2}\s*[-–—]\s*\d{1,2}[:.]\d{2})?\s*${'$'}/i.test(txt)) {
                        return true;
                    }
                }
                return false;
            }

            function isTimetableGrid(table) {
                var firstRows = table.querySelectorAll('tr');
                for (var r = 0; r < Math.min(firstRows.length, 3); r++) {
                    if (isWeekdayHeaderRow(firstRows[r])) return true;
                }

                if (table.closest && !table.closest('.dataTables_scrollHead')) {
                    var dtScroll = table.closest('.dataTables_scroll, .dataTables_wrapper');
                    if (dtScroll) {
                        var headTables = dtScroll.querySelectorAll('.dataTables_scrollHead table');
                        for (var ht = 0; ht < headTables.length; ht++) {
                            var hRows = headTables[ht].querySelectorAll('tr');
                            for (var hr = 0; hr < Math.min(hRows.length, 3); hr++) {
                                if (isWeekdayHeaderRow(hRows[hr])) return true;
                            }
                        }
                    }
                }

                // Check headers carefully so a 6-col substitution list is NOT misclassified
                var headerText = '';
                var ths = table.querySelectorAll('th, tr.mon_head td');
                for (var h = 0; h < ths.length; h++) {
                    headerText += ' ' + getCleanText(ths[h]).toLowerCase();
                }
                if (/(fach|lehrer|vertreter|bemerkung|hinweis|art|entfall|text)/.test(headerText)) {
                    return false;
                }

                if (firstRows.length >= 4) {
                    var cols = firstRows[1].querySelectorAll('td, th').length;
                    if (cols >= 5 && cols <= 7) {
                        return true;
                    }
                }
                return false;
            }

            function getListColumnMap(table) {
                var map = { fach: -1, klasse: -1, stunde: -1, raum: -1, art: -1, info: -1 };
                var headerCells = table.querySelectorAll('th');
                if (headerCells.length === 0) {
                    var firstRow = table.querySelector('tr');
                    if (firstRow) headerCells = firstRow.querySelectorAll('td');
                }
                for (var i = 0; i < headerCells.length; i++) {
                    var h = getCleanText(headerCells[i]).toLowerCase();
                    if (/^(fach|fächer|unterricht|u-fach|fa)\b/.test(h)) map.fach = i;
                    else if (/^(klasse|kurs|stufe|jg|kl)\b/.test(h)) map.klasse = i;
                    else if (/^(stunde|std|zeit)/.test(h)) map.stunde = i;
                    else if (/^(raum|rm)\b/.test(h)) map.raum = i;
                    else if (/^(art|typ)\b/.test(h)) map.art = i;
                    else if (/^(text|bemerkung|hinweis|info)/.test(h)) map.info = i;
                }
                return map;
            }

            /* ── Individual Lesson Card Finder Inside a Grid Cell ──────────────── */
            function looksLikeStyledBox(el) {
                try {
                    var st = window.getComputedStyle(el);
                    if (!st) return false;
                    var bg = st.backgroundColor || '';
                    var hasBg = bg !== '' && bg !== 'transparent' && bg !== 'rgba(0, 0, 0, 0)';
                    var hasBorder = (parseFloat(st.borderTopWidth) > 0 || parseFloat(st.borderLeftWidth) > 0) &&
                                    st.borderTopStyle !== 'none';
                    var hasRadius = parseFloat(st.borderTopLeftRadius) >= 2;
                    return hasBg || (hasBorder && hasRadius);
                } catch (e) {
                    return false;
                }
            }

            function splitBrLinesIntoSpans(container) {
                // Only split when >= 2 segments contain subject letters and it's not one lesson split into Fach/Lehrer/Raum
                if (container.querySelector('.isp-br-line')) {
                    return Array.prototype.slice.call(container.querySelectorAll('.isp-br-line'));
                }
                var groups = [[]];
                var children = Array.prototype.slice.call(container.childNodes);
                for (var i = 0; i < children.length; i++) {
                    var ch = children[i];
                    if (ch.nodeType === 1 && (ch.tagName === 'BR' || ch.tagName === 'HR')) {
                        groups.push([]);
                    } else {
                        groups[groups.length - 1].push(ch);
                    }
                }
                var nonEmptyGroups = groups.filter(function(g) {
                    var txt = g.map(function(n) { return n.textContent || ''; }).join('').trim();
                    return txt.length >= 1;
                });
                if (nonEmptyGroups.length < 2) return [];

                // Count how many lines look like an independent course/grade entry (e.g. "12 F 2.10", "12 M3")
                var courseLikeLines = 0;
                for (var j = 0; j < nonEmptyGroups.length; j++) {
                    var gTxt = nonEmptyGroups[j].map(function(n) { return getCleanText(n) || n.nodeValue || ''; }).join(' ').trim();
                    if (/\b\d{1,2}\s*[a-zäöüß]+/i.test(gTxt) || textMatchesUserCourses(gTxt)) {
                        courseLikeLines++;
                    }
                }
                if (courseLikeLines < 2) return [];

                var spans = [];
                container.innerHTML = '';
                for (var k = 0; k < nonEmptyGroups.length; k++) {
                    var sp = container.ownerDocument.createElement('div');
                    sp.className = 'isp-br-line';
                    for (var m = 0; m < nonEmptyGroups[k].length; m++) {
                        sp.appendChild(nonEmptyGroups[k][m]);
                    }
                    container.appendChild(sp);
                    spans.push(sp);
                }
                return spans;
            }

            function findLessonItemsInContainer(container) {
                if (!container) return [];

                // 1. Nested tables
                var innerTables = container.querySelectorAll('table');
                if (innerTables.length > 0) {
                    // Only consider top-level nested tables directly under container
                    var topInner = [];
                    for (var t = 0; t < innerTables.length; t++) {
                        var parentTbl = innerTables[t].parentElement && innerTables[t].parentElement.closest('table');
                        if (parentTbl === container.closest('table')) {
                            topInner.push(innerTables[t]);
                        }
                    }
                    if (topInner.length > 1) {
                        // Multiple inner tables: each inner table is typically 1 lesson card
                        return topInner;
                    }
                    if (topInner.length === 1) {
                        var itbl = topInner[0];
                        var rows = itbl.querySelectorAll('tr');
                        var rowItems = [];
                        for (var r = 0; r < rows.length; r++) {
                            var row = rows[r];
                            var tds = row.querySelectorAll('td');
                            // Check if horizontal parallel courses sit side-by-side in separate tds
                            if (tds.length >= 2) {
                                var multiCourseTds = 0;
                                for (var c = 0; c < tds.length; c++) {
                                    var ct = getCleanText(tds[c]);
                                    if (/[a-zäöüß]/i.test(ct) && ct.length >= 2) multiCourseTds++;
                                }
                                // If each td has full lesson info (grade/subject/room or >=2 tokens), split by td
                                var selfContainedTds = 0;
                                for (var c2 = 0; c2 < tds.length; c2++) {
                                    var ct2 = getCleanText(tds[c2]);
                                    if (tokenizeCandidateText(ct2).length >= 2 || /\d\.\d/.test(ct2)) selfContainedTds++;
                                }
                                if (selfContainedTds >= 2) {
                                    for (var c3 = 0; c3 < tds.length; c3++) {
                                        if (getCleanText(tds[c3]).length >= 1) rowItems.push(tds[c3]);
                                    }
                                    continue;
                                }
                            }
                            if (getCleanText(row).length >= 1) rowItems.push(row);
                        }
                        if (rowItems.length > 1) return rowItems;
                        if (rowItems.length === 1) return [itbl];
                    }
                }

                // 2. Semantic lesson/card classes (unwrap list/wrapper containers, keep outermost leaf cards)
                var semanticSel = '.timetable-data, [class*="timetable-data"], [class*="lesson"], [class*="entry"], [class*="event"], [class*="timetable-item"], [class*="timetable-entry"], [class*="course"], [class*="pill"], [class*="badge"], [class*="card"], [data-lesson], [data-entry], [data-course], [data-subject]';
                var semantic = container.querySelectorAll(semanticSel);
                if (semantic.length > 0) {
                    var isSemWrapper = function(node) {
                        var cls = (typeof node.className === 'string') ? node.className.toLowerCase() : '';
                        if (/(list|wrapper|container|group|grid|holder)/.test(cls)) return true;
                        var innerMatches = 0;
                        for (var c = 0; c < node.children.length; c++) {
                            var child = node.children[c];
                            if (child.matches && child.matches(semanticSel) && getCleanText(child).length >= 1) {
                                innerMatches++;
                            }
                        }
                        return innerMatches >= 2;
                    };
                    var topSem = [];
                    for (var i = 0; i < semantic.length; i++) {
                        var el = semantic[i];
                        if (el.classList && el.classList.contains('isp-badge')) continue;
                        if (getCleanText(el).length < 1) continue;
                        if (isSemWrapper(el)) continue;
                        var p = el.parentElement;
                        var coveredByAncestor = false;
                        while (p && p !== container) {
                            if (p.matches && p.matches(semanticSel) && !isSemWrapper(p)) {
                                coveredByAncestor = true;
                                break;
                            }
                            p = p.parentElement;
                        }
                        if (!coveredByAncestor) {
                            topSem.push(el);
                        }
                    }
                    if (topSem.length >= 1) return topSem;
                }

                // 3. Descend through single-element wrappers
                var cur = container;
                for (var depth = 0; depth < 4; depth++) {
                    var childEls = [];
                    for (var ci = 0; ci < cur.children.length; ci++) {
                        var ch = cur.children[ci];
                        if (ch.tagName === 'BR' || ch.tagName === 'SCRIPT' || ch.tagName === 'STYLE') continue;
                        if (ch.classList && ch.classList.contains('isp-badge')) continue;
                        if (getCleanText(ch).length >= 1) childEls.push(ch);
                    }
                    if (childEls.length === 1 && cur.childNodes.length <= 3) {
                        cur = childEls[0];
                    } else if (childEls.length >= 2) {
                        // Determine whether children are parallel lesson pills vs parts of ONE lesson
                        var styledCount = 0;
                        var courseLikeCount = 0;
                        for (var idx = 0; idx < childEls.length; idx++) {
                            var child = childEls[idx];
                            if (looksLikeStyledBox(child)) styledCount++;
                            var cText = getCleanText(child);
                            if (tokenizeCandidateText(cText).length >= 2 || textMatchesUserCourses(cText)) {
                                courseLikeCount++;
                            }
                        }
                        if (styledCount >= 2 || courseLikeCount >= 2 ||
                            (childEls.length >= 2 && (childEls[0].tagName === 'DIV' || childEls[0].tagName === 'P' || childEls[0].tagName === 'LI') && courseLikeCount >= 1 && styledCount >= 1)) {
                            return childEls;
                        }
                        break;
                    } else {
                        break;
                    }
                }

                // 4. <br>-separated plain lines inside cell
                if (cur.querySelectorAll('br').length > 0) {
                    var brLines = splitBrLinesIntoSpans(cur);
                    if (brLines.length >= 2) return brLines;
                }

                return [];
            }

            /* ── Parse Room & Teacher cleanly from card text ───────────────────── */
            function extractRoomFromElement(el, cleanText) {
                try {
                    if (el && el.querySelector) {
                        var roomEl = el.querySelector('.room, .substitutionRoom');
                        if (roomEl) {
                            var rt = getCleanText(roomEl);
                            if (rt) return rt;
                        }
                    }
                } catch (e) {}
                return extractRoom(cleanText);
            }

            function extractRoom(text) {
                var m = text.match(/(?:^|[^0-9])([rR]?\d{1,2}\.\d{2}[a-z]?|SH\d*|TH\d*|Aula|SP\d*)(?=[^0-9]|${'$'})/);
                return m ? m[1] : '';
            }

            function extractMatchedCourseName(text) {
                var courses = STATE.config.courses;
                var tokens = tokenizeCandidateText(text);
                for (var i = 0; i < courses.length; i++) {
                    var parsed = parseUserCourseEntry(courses[i]);
                    if (!parsed.subjectPart) continue;
                    for (var t = 0; t < tokens.length; t++) {
                        if (checkSubjectMatch(tokens[t], parsed.subjectPart)) {
                            return parsed.teacherPart ? (tokens[t] + ' (' + parsed.teacherPart + ')') : tokens[t];
                        }
                    }
                }
                return '';
            }

            function extractDayAndDateFromHeaderRow(row) {
                var dayMap = {};
                var dateMap = {};
                var hasAnyDate = false;
                var cells = row.querySelectorAll('th, td');
                var colIdx = 0;
                for (var c = 0; c < cells.length; c++) {
                    var span = parseInt(cells[c].getAttribute('colspan') || '1', 10) || 1;
                    var dowEl = cells[c].querySelector ? cells[c].querySelector('.timetable-header-dow') : null;
                    var txt = dowEl ? getCleanText(dowEl) : getCleanText(cells[c]);
                    var dayName = '';
                    if (/\b(mo|montag)\b/i.test(txt)) dayName = 'Montag';
                    else if (/\b(di|dienstag)\b/i.test(txt)) dayName = 'Dienstag';
                    else if (/\b(mi|mittwoch)\b/i.test(txt)) dayName = 'Mittwoch';
                    else if (/\b(do|donnerstag)\b/i.test(txt)) dayName = 'Donnerstag';
                    else if (/\b(fr|freitag)\b/i.test(txt)) dayName = 'Freitag';
                    else if (/\b(sa|samstag)\b/i.test(txt)) dayName = 'Samstag';

                    var dateEl = cells[c].querySelector ? cells[c].querySelector('.timetable-header-date') : null;
                    var dateTxt = '';
                    if (dateEl) {
                        var dMatch = getCleanText(dateEl).match(/\b(\d{2}\.\d{2}\.\d{4})\b/);
                        if (dMatch) {
                            dateTxt = dMatch[1];
                            hasAnyDate = true;
                        }
                    }
                    if (dayName) {
                        for (var s = 0; s < span; s++) {
                            dayMap[colIdx + s] = dayName;
                            if (dateTxt) dateMap[colIdx + s] = dateTxt;
                        }
                    }
                    colIdx += span;
                }
                return { days: dayMap, dates: dateMap, hasAnyDate: hasAnyDate };
            }

            function findDayColumns(table) {
                var best = { days: {}, dates: {}, hasAnyDate: false };
                var rows = table.querySelectorAll('tr');
                for (var r = 0; r < Math.min(rows.length, 3); r++) {
                    if (!isWeekdayHeaderRow(rows[r])) continue;
                    best = extractDayAndDateFromHeaderRow(rows[r]);
                    break;
                }
                if (!best.hasAnyDate && table.closest) {
                    var dtWrap = table.closest('.dataTables_scroll, .dataTables_wrapper');
                    if (dtWrap) {
                        var headTables = dtWrap.querySelectorAll('.dataTables_scrollHead table');
                        for (var h = 0; h < headTables.length; h++) {
                            var hRows = headTables[h].querySelectorAll('tr');
                            for (var hr = 0; hr < Math.min(hRows.length, 3); hr++) {
                                if (!isWeekdayHeaderRow(hRows[hr])) continue;
                                var candidate = extractDayAndDateFromHeaderRow(hRows[hr]);
                                if (candidate.hasAnyDate || Object.keys(best.days).length === 0) {
                                    best = candidate;
                                    break;
                                }
                            }
                            if (best.hasAnyDate) break;
                        }
                    }
                }
                return best;
            }

            /* ── Main Filter Pass ──────────────────────────────────────────────── */
            STATE.runAll = function() {
                var courses = STATE.config.courses;
                var isPlanPage = isTimetablePagePath();

                // Timetable filtering and the course banner must only run on timetable pages.
                // Login, print, Files, Mail and all other IServ pages must keep their native DOM.
                if (isLoginPage(document) || isPrintPage(document) || !isPlanPage) {
                    cleanupTimetableUi();
                    return;
                }

                if (!courses || courses.length === 0) return;

                var allDocs = getAllDocs(document);
                var total = 0, cancelled = 0, changed = 0;
                var hiddenFilteredCount = 0;
                var scannedSlotsCount = 0;
                var planDate = extractPlanDate(allDocs);
                var weeklyLessons = [];
                var allLessons = [];
                var isPlanPageForStyles = true;
                matchCountsByCourse = {};
                var cellHtmlSample = '';
                var tablesInfo = [];

                allDocs.forEach(function(doc) {
                    // Find top-level tables
                    var topLevelTables = [];
                    doc.querySelectorAll('table').forEach(function(tbl) {
                        if (!tbl.parentElement || !tbl.parentElement.closest('table')) {
                            topLevelTables.push(tbl);
                        }
                    });

                    injectStyles(doc, isPlanPageForStyles);

                    // Clean previous filter classes gently
                    unmarkAll(doc);

                    topLevelTables.forEach(function(table, tblIdx) {
                        if (table.classList.contains('printerchoice') ||
                            (table.closest && table.closest('.print-job, form[name="print"]'))) {
                            return;
                        }
                        var tblHidden = false;
                        try {
                            var ts = window.getComputedStyle(table);
                            tblHidden = (table.offsetParent === null) || (ts && ts.display === 'none');
                        } catch (e) {}
                        var tblMatchedHere = 0;
                        var tblHiddenItemsHere = 0;
                        var tblIsGrid = isTimetableGrid(table);
                        if (tblIsGrid) {
                            table.classList.add('isp-grid-table');
                            var colInfo = findDayColumns(table);
                            var dayMap = colInfo.days;
                            var dateMap = colInfo.dates;
                            var dayCols = Object.keys(dayMap).map(function(k) { return parseInt(k, 10); });
                            var minDayCol = dayCols.length > 0 ? Math.min.apply(null, dayCols) : 1;
                            var rows = Array.prototype.slice.call(table.rows || []);
                            var activeSpans = {};
                            var activeSpanTexts = {};
                            var lastPeriodLabel = '';

                            function buildCombinedPeriodLabel(parts, lessonRowSpan) {
                                var cleaned = [];
                                parts.forEach(function(p) {
                                    if (p && cleaned.indexOf(p) === -1) cleaned.push(p);
                                });
                                var joined = cleaned.join(' ');
                                if (lessonRowSpan && lessonRowSpan > 1 && cleaned.length > 0) {
                                    var mNum = cleaned[0].match(/^\s*0?(\d{1,2})\s*${'$'}/);
                                    if (mNum) {
                                        var startN = parseInt(mNum[1], 10);
                                        var endN = startN + lessonRowSpan - 1;
                                        if (endN > startN && endN <= 14) {
                                            cleaned[0] = startN + '-' + endN;
                                            return cleaned.join(' ');
                                        }
                                    }
                                }
                                return joined;
                            }

                            rows.forEach(function(row, rowIdx) {
                                if (isWeekdayHeaderRow(row) || row.closest('thead')) return;

                                var cells = row.children;
                                var logicalCol = 0;
                                var rowPeriodParts = [];

                                for (var ci = 0; ci < cells.length; ci++) {
                                    while (activeSpans[logicalCol] && activeSpans[logicalCol] > 0) {
                                        if (logicalCol < minDayCol && activeSpanTexts[logicalCol]) {
                                            rowPeriodParts.push(activeSpanTexts[logicalCol]);
                                        }
                                        activeSpans[logicalCol]--;
                                        if (activeSpans[logicalCol] <= 0) {
                                            delete activeSpanTexts[logicalCol];
                                        }
                                        logicalCol++;
                                    }

                                    var td = cells[ci];
                                    if (!td || (td.tagName !== 'TD' && td.tagName !== 'TH')) continue;

                                    var rSpan = parseInt(td.getAttribute('rowspan') || '1', 10) || 1;
                                    var cSpan = parseInt(td.getAttribute('colspan') || '1', 10) || 1;
                                    if (rSpan > 1) {
                                        var spanTxt = getCleanText(td);
                                        for (var cs = 0; cs < cSpan; cs++) {
                                            activeSpans[logicalCol + cs] = rSpan - 1;
                                            if ((logicalCol + cs) < minDayCol && spanTxt) {
                                                activeSpanTexts[logicalCol + cs] = spanTxt;
                                            }
                                        }
                                    }

                                    var thisCol = logicalCol;
                                    logicalCol += cSpan;

                                    if ((thisCol < minDayCol && !dayMap[thisCol]) || isPeriodOrTimeCell(td, thisCol)) {
                                        var pTxt = getCleanText(td);
                                        if (pTxt) {
                                            rowPeriodParts.push(pTxt);
                                        }
                                        continue;
                                    }

                                    if (rowPeriodParts.length === 0 && lastPeriodLabel) {
                                        rowPeriodParts.push(lastPeriodLabel);
                                    }
                                    var rowPeriodLabel = buildCombinedPeriodLabel(rowPeriodParts, 1);
                                    if (rowPeriodLabel) {
                                        lastPeriodLabel = rowPeriodLabel;
                                    }
                                    var cellPeriodLabel = buildCombinedPeriodLabel(rowPeriodParts, rSpan) || rowPeriodLabel;

                                    if (!tblHidden) scannedSlotsCount++;
                                    var dayName = dayMap[thisCol] || ('Tag ' + thisCol);
                                    var dayDate = dateMap[thisCol] || '';
                                    var tdText = getCleanText(td);
                                    if (tdText.length < 1) {
                                        td.classList.add('isp-hidden-slot');
                                        continue;
                                    }

                                    var richCards = td.querySelectorAll('.timetable-data');
                                    if (richCards.length > 0) {
                                        richCards.forEach(collectRichCourseCard);
                                    } else {
                                        var subSpans = td.querySelectorAll('.subject, .substitutionSubject');
                                        if (subSpans.length > 0) {
                                            subSpans.forEach(function(sp) { collectDiscoveredSubjects(getCleanText(sp)); });
                                        } else {
                                            collectDiscoveredSubjects(tdText);
                                        }
                                    }
                                    var lessonItems = findLessonItemsInContainer(td);
                                    if (!tblHidden && !cellHtmlSample && tdText.length > 15) {
                                        var samples = [];
                                        td.querySelectorAll('.timetable-data').forEach(function(dd) {
                                            if (samples.length < 4) {
                                                var spInfo = [];
                                                dd.querySelectorAll('span').forEach(function(sp) {
                                                    var spc = (typeof sp.className === 'string' ? sp.className : '');
                                                    if (spc) spInfo.push(spc + '=' + JSON.stringify((sp.textContent || '').trim()));
                                                });
                                                samples.push('{' + spInfo.join(', ') + '}');
                                            }
                                        });
                                        cellHtmlSample = samples.join(' | ');
                                    }

                                    if (lessonItems.length > 0) {
                                        var cellHasMatch = false;
                                        lessonItems.forEach(function(item) {
                                            var itemText = getCleanText(item);
                                            if (!tblHidden) {
                                                var rawRepl = getAnySameCourseReplacement(item);
                                                var rawSt = getStatus(item, itemText, rawRepl);
                                                var rawDisplayText = rawRepl
                                                    ? (rawSt === 'normal' ? getCleanText(rawRepl.changeWrap) : getCleanTextExcluding(item, rawRepl.legacyWrap))
                                                    : itemText;
                                                var rawDisplayRoom = rawRepl
                                                    ? extractRoomFromElement(rawRepl.changeWrap, getCleanText(rawRepl.changeWrap))
                                                    : extractRoomFromElement(item, itemText);
                                                var rawSubjTarget = rawRepl ? rawRepl.changeWrap : item;
                                                var rawSubj = extractStructuredSubject(rawSubjTarget);
                                                var rawTeacher = extractTeacherFromElement(rawSubjTarget) || extractTeacherFromElement(item);
                                                allLessons.push({
                                                    day: dayName,
                                                    date: dayDate,
                                                    period: cellPeriodLabel || String(rowIdx),
                                                    course: rawSubj || rawDisplayText,
                                                    subject: rawSubj,
                                                    teacher: rawTeacher,
                                                    room: rawDisplayRoom,
                                                    status: rawSt.toUpperCase(),
                                                    info: rawDisplayText
                                                });
                                            }
                                            if (itemMatchesUserCourses(item, itemText)) {
                                                cellHasMatch = true;
                                                tblMatchedHere++;
                                                var repl = getSameCourseReplacement(item);
                                                var st = getStatus(item, itemText, repl);
                                                var displayText = repl
                                                    ? (st === 'normal' ? getCleanText(repl.changeWrap) : getCleanTextExcluding(item, repl.legacyWrap))
                                                    : itemText;
                                                var displayRoom = repl
                                                    ? extractRoomFromElement(repl.changeWrap, getCleanText(repl.changeWrap))
                                                    : extractRoomFromElement(item, itemText);
                                                markVisibleMatch(item, st);
                                                addStatusBadge(item, st);

                                                if (!tblHidden) {
                                                    total++;
                                                    if (st === 'cancelled') cancelled++;
                                                    if (st !== 'normal') changed++;

                                                    weeklyLessons.push({
                                                        day: dayName,
                                                        date: dayDate,
                                                        period: cellPeriodLabel || String(rowIdx),
                                                        course: extractMatchedCourseName(displayText),
                                                        room: displayRoom,
                                                        status: st.toUpperCase(),
                                                        info: displayText
                                                    });
                                                }
                                            } else {
                                                markHidden(item);
                                                tblHiddenItemsHere++;
                                                if (!tblHidden) hiddenFilteredCount++;
                                            }
                                        });

                                        // Clean empty wrapper tables inside td
                                        td.querySelectorAll('table').forEach(function(itbl) {
                                            if (itbl.classList.contains('isp-match') || itbl.classList.contains('isp-hide')) return;
                                            if (itbl.querySelectorAll('.isp-match').length === 0) {
                                                markHidden(itbl);
                                            }
                                        });

                                        if (!cellHasMatch) {
                                            td.classList.add('isp-hidden-slot');
                                        }
                                    } else {
                                        if (!tblHidden) {
                                            var rawRepl2 = getAnySameCourseReplacement(td);
                                            var rawSt2 = getStatus(td, tdText, rawRepl2);
                                            var rawDisplayText2 = rawRepl2
                                                ? (rawSt2 === 'normal' ? getCleanText(rawRepl2.changeWrap) : getCleanTextExcluding(td, rawRepl2.legacyWrap))
                                                : tdText;
                                            var rawDisplayRoom2 = rawRepl2
                                                ? extractRoomFromElement(rawRepl2.changeWrap, getCleanText(rawRepl2.changeWrap))
                                                : extractRoomFromElement(td, tdText);
                                            var rawSubjTarget2 = rawRepl2 ? rawRepl2.changeWrap : td;
                                            var rawSubj2 = extractStructuredSubject(rawSubjTarget2);
                                            var rawTeacher2 = extractTeacherFromElement(rawSubjTarget2) || extractTeacherFromElement(td);
                                            allLessons.push({
                                                day: dayName,
                                                date: dayDate,
                                                period: cellPeriodLabel || String(rowIdx),
                                                course: rawSubj2 || rawDisplayText2,
                                                subject: rawSubj2,
                                                teacher: rawTeacher2,
                                                room: rawDisplayRoom2,
                                                status: rawSt2.toUpperCase(),
                                                info: rawDisplayText2
                                            });
                                        }
                                        if (itemMatchesUserCourses(td, tdText)) {
                                            tblMatchedHere++;
                                            var repl2 = getSameCourseReplacement(td);
                                            var st2 = getStatus(td, tdText, repl2);
                                            var displayText2 = repl2
                                                ? (st2 === 'normal' ? getCleanText(repl2.changeWrap) : getCleanTextExcluding(td, repl2.legacyWrap))
                                                : tdText;
                                            var displayRoom2 = repl2
                                                ? extractRoomFromElement(repl2.changeWrap, getCleanText(repl2.changeWrap))
                                                : extractRoomFromElement(td, tdText);
                                            markVisibleMatch(td, st2);
                                            addStatusBadge(td, st2);
                                            if (!tblHidden) {
                                                total++;
                                                if (st2 === 'cancelled') cancelled++;
                                                if (st2 !== 'normal') changed++;

                                                weeklyLessons.push({
                                                    day: dayName,
                                                    date: dayDate,
                                                    period: cellPeriodLabel || String(rowIdx),
                                                    course: extractMatchedCourseName(displayText2),
                                                    room: displayRoom2,
                                                    status: st2.toUpperCase(),
                                                    info: displayText2
                                                });
                                            }
                                        } else {
                                            td.classList.add('isp-hidden-slot');
                                            tblHiddenItemsHere++;
                                        }
                                    }
                                }
                            });
                        } else {
                            // MODE 2: Substitution List Table
                            var colMap = getListColumnMap(table);
                            var listRows = Array.prototype.slice.call(table.rows || []);
                            listRows.forEach(function(row) {
                                if (row.querySelector('th') || row.classList.contains('mon_head') || row.classList.contains('inline_header')) {
                                    return;
                                }
                                var cells = row.querySelectorAll('td');
                                if (cells.length === 0) return;

                                if (!tblHidden) scannedSlotsCount++;
                                var matchesUser = false;
                                var subjectText = '';

                                if (colMap.fach !== -1 && cells.length > colMap.fach) {
                                    subjectText = getCleanText(cells[colMap.fach]);
                                    matchesUser = textMatchesUserCourses(subjectText);
                                }
                                if (!matchesUser && colMap.klasse !== -1 && cells.length > colMap.klasse) {
                                    var klasseText = getCleanText(cells[colMap.klasse]);
                                    if (textMatchesUserCourses(klasseText)) {
                                        matchesUser = true;
                                        subjectText = subjectText || klasseText;
                                    }
                                }
                                if (!matchesUser && colMap.fach === -1 && colMap.klasse === -1) {
                                    // Unknown header layout: inspect up to first 3 columns only (skip Lehrer/Text)
                                    for (var c = 0; c < Math.min(cells.length, 3); c++) {
                                        var ct = getCleanText(cells[c]);
                                        if (textMatchesUserCourses(ct)) {
                                            matchesUser = true;
                                            subjectText = ct;
                                            break;
                                        }
                                    }
                                }

                                if (!tblHidden) {
                                    var rawRowText = getCleanText(row);
                                    var rawSt3 = getStatus(row, rawRowText);
                                    var rawSubj3 = '';
                                    if (colMap.fach !== -1 && cells.length > colMap.fach) {
                                        rawSubj3 = getCleanText(cells[colMap.fach]);
                                    } else if (colMap.klasse !== -1 && cells.length > colMap.klasse) {
                                        rawSubj3 = getCleanText(cells[colMap.klasse]);
                                    } else {
                                        rawSubj3 = extractStructuredSubject(row);
                                    }
                                    var rawPeriod3 = (colMap.stunde !== -1 && cells[colMap.stunde])
                                        ? getCleanText(cells[colMap.stunde])
                                        : getCleanText(cells[0]);
                                    var rawRoom3 = (colMap.raum !== -1 && cells[colMap.raum])
                                        ? getCleanText(cells[colMap.raum])
                                        : extractRoom(rawRowText);
                                    var rawTeacher3 = extractTeacherFromElement(row);
                                    allLessons.push({
                                        day: planDate || 'Vertretungsplan',
                                        period: rawPeriod3,
                                        course: rawSubj3 || rawRowText,
                                        subject: rawSubj3,
                                        teacher: rawTeacher3,
                                        room: rawRoom3,
                                        status: rawSt3.toUpperCase(),
                                        info: rawRowText
                                    });
                                }

                                if (matchesUser) {
                                    tblMatchedHere++;
                                    var rowText = getCleanText(row);
                                    var st3 = getStatus(row, rowText);
                                    markVisibleMatch(row, st3);
                                    addStatusBadge(row, st3);
                                    if (!tblHidden) {
                                        total++;
                                        if (st3 === 'cancelled') cancelled++;
                                        if (st3 !== 'normal') changed++;

                                        var periodText = (colMap.stunde !== -1 && cells[colMap.stunde])
                                            ? getCleanText(cells[colMap.stunde])
                                            : getCleanText(cells[0]);
                                        var roomText = (colMap.raum !== -1 && cells[colMap.raum])
                                            ? getCleanText(cells[colMap.raum])
                                            : extractRoom(rowText);

                                        weeklyLessons.push({
                                            day: planDate || 'Vertretungsplan',
                                            period: periodText,
                                            course: extractMatchedCourseName(subjectText || rowText),
                                            room: roomText,
                                            status: st3.toUpperCase(),
                                            info: rowText
                                        });
                                    }
                                } else {
                                    markHidden(row);
                                    tblHiddenItemsHere++;
                                    if (!tblHidden) hiddenFilteredCount++;
                                }
                            });
                        }
                        tablesInfo.push({
                            idx: tblIdx,
                            id: table.id || '',
                            hidden: tblHidden,
                            isGrid: tblIsGrid,
                            rows: (table.rows ? table.rows.length : 0),
                            matched: tblMatchedHere,
                            hiddenOthers: tblHiddenItemsHere
                        });
                    });

                    // MODE 3: Non-<table> Div/FullCalendar Grids (e.g. dsa-timetable / FullCalendar)
                    var divCardSel = '.fc-event, .fc-timegrid-event, .fc-daygrid-event, [class*="timetable"] [class*="lesson"], [class*="timetable"] [class*="entry"], [class*="timetable"] [class*="event"], [class*="timetable"] [class*="item"], [class*="timetable"] [class*="card"]';
                    var divCards = doc.querySelectorAll(divCardSel);
                    divCards.forEach(function(card) {
                        if (card.closest('table') || card.classList.contains('isp-match') || card.classList.contains('isp-hide')) return;
                        // Skip wrapper divs that themselves contain multiple inner cards
                        if (card.querySelectorAll(divCardSel).length >= 2) return;
                        var cText = getCleanText(card);
                        if (cText.length < 1) return;
                        scannedSlotsCount++;
                        collectDiscoveredSubjects(cText);
                        var rawSt4 = getStatus(card, cText);
                        var rawSubj4 = extractStructuredSubject(card);
                        var rawTeacher4 = extractTeacherFromElement(card);
                        allLessons.push({
                            day: planDate || 'Stundenplan',
                            period: '',
                            course: rawSubj4 || cText,
                            subject: rawSubj4,
                            teacher: rawTeacher4,
                            room: extractRoom(cText),
                            status: rawSt4.toUpperCase(),
                            info: cText
                        });
                        if (textMatchesUserCourses(cText)) {
                            total++;
                            var st4 = getStatus(card, cText);
                            markVisibleMatch(card, st4);
                            addStatusBadge(card, st4);
                            if (st4 === 'cancelled') cancelled++;
                            if (st4 !== 'normal') changed++;
                            weeklyLessons.push({
                                day: planDate || 'Stundenplan',
                                period: '',
                                course: extractMatchedCourseName(cText),
                                room: extractRoom(cText),
                                status: st4.toUpperCase(),
                                info: cText
                            });
                        } else {
                            markHidden(card);
                        }
                    });

                    // Attach MutationObserver once per doc
                    if (!STATE.observers.has(doc) && doc.body) {
                        try {
                            var debTimer = null;
                            var obs = new MutationObserver(function(mutations) {
                                var meaningful = mutations.some(function(m) {
                                    for (var i = 0; i < m.addedNodes.length; i++) {
                                        var n = m.addedNodes[i];
                                        if (n.nodeType === 1 && n.id !== 'isp-banner' && !(n.classList && n.classList.contains('isp-badge'))) {
                                            return true;
                                        }
                                    }
                                    return false;
                                });
                                if (!meaningful) return;
                                clearTimeout(debTimer);
                                debTimer = setTimeout(function() { STATE.runAll(); }, 350);
                            });
                            obs.observe(doc.body, { childList: true, subtree: true });
                            STATE.observers.set(doc, obs);
                        } catch (e) {}
                    }
                });

                // Update floating in-page status banner
                var isTimetablePage = window.location.pathname.indexOf('/timetable') !== -1;
                var banner = document.getElementById('isp-banner');
                var shouldShowBanner = isTimetablePage
                    ? (total === 0 && scannedSlotsCount > 0)
                    : true;

                if (!shouldShowBanner) {
                    if (banner) banner.remove();
                    if (document.body) document.body.classList.remove('isp-has-banner');
                } else {
                    if (!banner) {
                        banner = document.createElement('div');
                        banner.id = 'isp-banner';
                        banner.onclick = function() {
                            if (window.AndroidBridge && window.AndroidBridge.onBannerClick) {
                                window.AndroidBridge.onBannerClick();
                            }
                        };
                    }

                    var dateStr = planDate ? (' [' + planDate + ']') : '';
                    if (cancelled > 0) {
                        banner.className = 'warn';
                        banner.textContent = (cancelled === 1 ? 'AUSFALL: 1 Stunde entfällt' : 'AUSFALL: ' + cancelled + ' Stunden entfallen') + dateStr;
                    } else if (changed > 0) {
                        banner.className = 'info';
                        banner.textContent = 'HINWEIS: ' + changed + ' Änderung' + (changed > 1 ? 'en' : '') + dateStr;
                    } else if (total > 0) {
                        banner.className = 'ok';
                        banner.textContent = 'Filter aktiv: ' + total + ' Stunde' + (total > 1 ? 'n' : '') + dateStr;
                    } else if (scannedSlotsCount > 0) {
                        banner.className = 'info';
                        banner.textContent = 'Keine Treffer für (' + courses.join(', ') + ')' + dateStr;
                    } else {
                        banner.className = 'info';
                        banner.textContent = 'IServPlan: Öffne links im Menü deinen Stundenplan';
                    }

                    if (document.body) {
                        if (banner.parentNode !== document.body || document.body.firstChild !== banner) {
                            document.body.insertBefore(banner, document.body.firstChild);
                        }
                        document.body.classList.add('isp-has-banner');
                    }
                }

                // Bridge callbacks back to Kotlin
                try {
                    if (window.AndroidBridge) {
                        if (window.AndroidBridge.onFilterResult) {
                            window.AndroidBridge.onFilterResult(JSON.stringify({
                                total: total,
                                cancelled: cancelled,
                                changed: changed,
                                scanned: scannedSlotsCount,
                                date: planDate
                            }));
                        }
                        var richList = Object.keys(richDiscoveredMap).map(function(k) {
                            var entry = richDiscoveredMap[k];
                            return {
                                subject: entry.subject,
                                teacher: entry.teacher,
                                rooms: Object.keys(entry.roomsMap).slice(0, 4).join(', ')
                            };
                        });
                        var richJson = JSON.stringify(richList.slice(0, 120));
                        if (richJson !== STATE.lastRichHash && richList.length > 0) {
                            STATE.lastRichHash = richJson;
                            if (window.AndroidBridge.onRichCoursesDiscovered) {
                                window.AndroidBridge.onRichCoursesDiscovered(richJson);
                            }
                        }

                        var lessonsJson = JSON.stringify(weeklyLessons);
                        if (lessonsJson !== STATE.lastExtractedHash) {
                            STATE.lastExtractedHash = lessonsJson;
                            if (window.AndroidBridge.onWeeklyPlanExtracted) {
                                window.AndroidBridge.onWeeklyPlanExtracted(lessonsJson);
                            }
                            if (window.AndroidBridge.onDiscoveredCourses) {
                                window.AndroidBridge.onDiscoveredCourses(JSON.stringify(Object.keys(discoveredSet).slice(0, 80)));
                            }
                            if (window.AndroidBridge.onDiagnostic) {
                                window.AndroidBridge.onDiagnostic(JSON.stringify({
                                    countsByCourse: matchCountsByCourse,
                                    tablesInfo: tablesInfo,
                                    cellSample: cellHtmlSample,
                                    firstLessons: weeklyLessons.slice(0, 12)
                                }));
                            }
                        }

                        var allLessonsJson = JSON.stringify(allLessons);
                        if (allLessonsJson !== STATE.lastAllExtractedHash) {
                            STATE.lastAllExtractedHash = allLessonsJson;
                            if (window.AndroidBridge.onAllPlanLessonsExtracted) {
                                window.AndroidBridge.onAllPlanLessonsExtracted(allLessonsJson);
                            }
                        }
                    }
                } catch (e) {}

                return total;
            };

            var runDebounce = null;
            function scheduleRun(delay) {
                clearTimeout(runDebounce);
                runDebounce = setTimeout(function() { STATE.runAll(); }, delay || 200);
            }

            STATE.runAll();
            setTimeout(function() { STATE.runAll(); }, 500);
            setTimeout(function() { STATE.runAll(); }, 1500);
            if (!STATE.intervalId) {
                STATE.intervalId = setInterval(function() { STATE.runAll(); }, 3000);
            }
            if (!STATE.netHooked) {
                STATE.netHooked = true;
                try {
                    if (window.fetch) {
                        var origFetch = window.fetch;
                        window.fetch = function() {
                            return origFetch.apply(this, arguments).then(function(res) {
                                scheduleRun(200);
                                return res;
                            });
                        };
                    }
                    if (window.XMLHttpRequest && window.XMLHttpRequest.prototype) {
                        var origSend = window.XMLHttpRequest.prototype.send;
                        window.XMLHttpRequest.prototype.send = function() {
                            this.addEventListener('loadend', function() {
                                scheduleRun(200);
                            });
                            return origSend.apply(this, arguments);
                        };
                    }
                } catch (e) {}
            }
        })();
        """.trimIndent()
    }

    /**
     * Safely searches the IServ sidebar/navigation DOM for the real Timetable link and clicks it.
     * Avoids hardcoding URLs that might return 404.
     */
    fun buildSmartNavigateToPlanScript(): String {
        return """
        (function() {
            var href = window.location.href;
            if (href.indexOf('/login') !== -1 || href.indexOf('/auth/auth') !== -1) return 'login';
            if (href.indexOf('/timetable') !== -1 || href.indexOf('/plan') !== -1) return 'already_on_plan';

            var selectors = [
                'a[href*="/iserv/timetable"]',
                'a[href*="/timetable"]',
                'a[href*="/iserv/plan"]',
                'a[href*="/plan"]'
            ];
            for (var i = 0; i < selectors.length; i++) {
                var el = document.querySelector(selectors[i]);
                if (el && el.href) {
                    window.location.href = el.href;
                    return 'navigated:' + el.href;
                }
            }
            // Fallback by German link text in nav menu
            var links = document.querySelectorAll('a');
            for (var j = 0; j < links.length; j++) {
                var txt = (links[j].textContent || '').trim().toLowerCase();
                if (txt === 'stundenplan' || txt === 'vertretungsplan' || txt === 'pläne') {
                    links[j].click();
                    return 'clicked:' + txt;
                }
            }
            return 'not_found';
        })();
        """.trimIndent()
    }

    /**
     * Finds the real IServ Dateien link in the current navigation DOM and opens it.
     * Avoids hardcoding a school-specific URL when the live link is available.
     */
    fun buildSmartNavigateToFilesScript(): String {
        return """
        (function() {
            var href = window.location.href;
            if (href.indexOf('/login') !== -1 || href.indexOf('/auth/auth') !== -1) return 'login';
            if (href.indexOf('/iserv/file/') !== -1) return 'already_on_files';

            var selectors = [
                'li.menu-item-file a[href*="/iserv/file/"]',
                'a.menu-item-file[href*="/iserv/file/"]',
                'a[href*="/iserv/file/-/Files"]'
            ];
            for (var i = 0; i < selectors.length; i++) {
                var el = document.querySelector(selectors[i]);
                if (el && el.href) {
                    window.location.href = el.href;
                    return 'navigated:' + el.href;
                }
            }
            var links = document.querySelectorAll('a');
            for (var j = 0; j < links.length; j++) {
                var txt = (links[j].textContent || '').trim().toLowerCase();
                if (txt === 'dateien' || txt === 'eigene dateien') {
                    links[j].click();
                    return 'clicked:' + txt;
                }
            }
            return 'not_found';
        })();
        """.trimIndent()
    }
}
