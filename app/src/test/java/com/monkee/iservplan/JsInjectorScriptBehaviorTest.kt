package com.monkee.iservplan

import com.monkee.iservplan.data.JsInjector
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * Runs the generated JsInjector JavaScript helpers in Node when Node.js is available.
 * This verifies the real inline-display save/restore logic and exact route matching.
 */
class JsInjectorScriptBehaviorTest {

    private fun buildScript(): String = JsInjector.buildFilterScript(
        courses = listOf("ph", "E1", "M3"),
        darkMode = false,
        hideNav = false
    )

    private fun extractBetween(script: String, start: String, end: String): String {
        val startIndex = script.indexOf(start)
        assertTrue("Missing marker $start", startIndex >= 0)
        val contentStart = startIndex + start.length
        val endIndex = script.indexOf(end, contentStart)
        assertTrue("Missing marker $end", endIndex >= 0)
        return script.substring(contentStart, endIndex)
    }

    private fun nodeAvailable(): Boolean {
        return try {
            val process = ProcessBuilder("node", "--version")
                .redirectErrorStream(true)
                .start()
            process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0
        } catch (e: Exception) {
            false
        }
    }

    private fun runNode(js: String) {
        assumeTrue("Node.js is not available; skipping JS behavior regression test", nodeAvailable())
        val file = Files.createTempFile("surfskin-js-test-", ".js")
        try {
            Files.write(file, js.toByteArray(StandardCharsets.UTF_8))
            val process = ProcessBuilder("node", file.toAbsolutePath().toString())
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Node test timed out. Output:\n$output", process.waitFor(20, TimeUnit.SECONDS))
            assertTrue("Node test failed with exit ${process.exitValue()}:\n$output", process.exitValue() == 0)
            assertTrue("Node test produced no success marker:\n$output", output.contains("JS_TEST_OK"))
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun `js timetable route detection accepts only explicit routes and rejects plan substrings`() {
        val script = buildScript()
        val pathJs = extractBetween(script, "/* ISP_TIMETABLE_PATH_START */", "/* ISP_TIMETABLE_PATH_END */")
        val nodeJs = """
            $pathJs
            const cases = [
              ['/iserv/timetable', true],
              ['/iserv/timetable/', true],
              ['/iserv/dsa-timetable/timetable', true],
              ['/iserv/dsa-timetable/timetable/', true],
              ['/iserv/plan', true],
              ['/iserv/vertretungsplan', true],
              ['/iserv/stundenplan', true],
              ['/iserv/file/-/Files', false],
              ['/iserv/print', false],
              ['/iserv/login', false],
              ['/auth/auth', false],
              ['/iserv/mail', false],
              ['/iserv/calendar', false],
              ['/iserv/plant-watering', false],
              ['/iserv/planning', false],
              ['/iserv/files/plan', false],
              ['/iserv/my-plan', false],
              ['/iserv/timetable-archive', false],
              ['/iserv/job/12345', false]
            ];
            for (const [path, expected] of cases) {
              globalThis.window = { location: { pathname: path } };
              const actual = isTimetablePagePath();
              if (actual !== expected) {
                console.error('FAIL route ' + path + ' expected ' + expected + ' got ' + actual);
                process.exit(1);
              }
            }
            console.log('JS_TEST_OK routes');
        """.trimIndent()
        runNode(nodeJs)
    }

    @Test
    fun `js visibility helpers preserve inline display values priorities and repeated cleanup`() {
        val script = buildScript()
        val helpers = extractBetween(script, "/* ISP_VISIBILITY_HELPERS_START */", "/* ISP_VISIBILITY_HELPERS_END */")
        val nodeJs = """
            $helpers
            class FakeElement {
              constructor(tag, displayValue, displayPriority) {
                this.tagName = tag || 'DIV';
                this._attrs = new Map();
                this._classes = new Set();
                this._style = new Map();
                if (displayValue !== null && displayValue !== undefined) {
                  this._style.set('display', { value: displayValue, priority: displayPriority || '' });
                }
                this.classList = {
                  add: (...names) => names.forEach((name) => this._classes.add(name)),
                  remove: (...names) => names.forEach((name) => this._classes.delete(name)),
                  contains: (name) => this._classes.has(name)
                };
                this.style = {
                  getPropertyValue: (name) => {
                    const entry = this._style.get(name);
                    return entry ? entry.value : '';
                  },
                  getPropertyPriority: (name) => {
                    const entry = this._style.get(name);
                    return entry ? entry.priority : '';
                  },
                  setProperty: (name, value, priority) => {
                    this._style.set(name, { value: String(value), priority: priority || '' });
                  },
                  removeProperty: (name) => {
                    this._style.delete(name);
                  }
                };
              }
              getAttribute(name) {
                return this._attrs.has(name) ? this._attrs.get(name) : null;
              }
              setAttribute(name, value) {
                this._attrs.set(name, String(value));
              }
              removeAttribute(name) {
                this._attrs.delete(name);
              }
              remove() {
                this._removed = true;
              }
            }
            class FakeDocument {
              constructor(elements) {
                this.elements = elements;
              }
              querySelectorAll(selector) {
                if (selector.indexOf('.isp-hide') !== -1) {
                  return this.elements.filter((el) =>
                    el.classList.contains('isp-hide') ||
                    el.getAttribute('data-isp-display-saved') === '1');
                }
                if (selector.indexOf('.isp-hidden-slot') !== -1) {
                  const classes = ['isp-hidden-slot', 'isp-match', 'isp-normal', 'isp-cancelled', 'isp-substitution', 'isp-eva', 'isp-room-change', 'isp-shifted'];
                  return this.elements.filter((el) => classes.some((name) => el.classList.contains(name)));
                }
                if (selector === 'table.isp-grid-table') {
                  return this.elements.filter((el) => el.tagName === 'TABLE' && el.classList.contains('isp-grid-table'));
                }
                if (selector === '.isp-badge') {
                  return this.elements.filter((el) => el.classList.contains('isp-badge'));
                }
                return [];
              }
            }
            function assert(condition, message) {
              if (!condition) {
                console.error('FAIL: ' + message);
                process.exit(1);
              }
            }
            function expectDisplay(el, value, priority, message) {
              assert(el.style.getPropertyValue('display') === value,
                message + ': value expected [' + value + '] got [' + el.style.getPropertyValue('display') + ']');
              assert(el.style.getPropertyPriority('display') === priority,
                message + ': priority expected [' + priority + '] got [' + el.style.getPropertyPriority('display') + ']');
            }

            // Normal inline values are hidden by the SurfSkin class and restored untouched.
            for (const [label, value, priority] of [
              ['display:none', 'none', ''],
              ['display:flex', 'flex', ''],
              ['display:block', 'block', '']
            ]) {
              const el = new FakeElement('DIV', value, priority);
              markHidden(el);
              assert(el.classList.contains('isp-hide'), label + ' gets isp-hide class');
              expectDisplay(el, value, priority, label + ' untouched while hidden');
              assert(!el.getAttribute('data-isp-display-saved'), label + ' does not need saved inline override');
              restoreHiddenElement(el);
              assert(!el.classList.contains('isp-hide'), label + ' class removed');
              expectDisplay(el, value, priority, label + ' restored after cleanup');
            }

            // Missing inline display stays missing.
            const missing = new FakeElement('DIV', null, '');
            markHidden(missing);
            assert(missing.classList.contains('isp-hide'), 'missing display gets class');
            assert(!missing.getAttribute('data-isp-display-saved'), 'missing display does not save override');
            expectDisplay(missing, '', '', 'missing display stays empty while hidden');
            restoreHiddenElement(missing);
            assert(!missing.classList.contains('isp-hide'), 'missing display class removed');
            expectDisplay(missing, '', '', 'missing display stays empty after cleanup');

            // Inline !important values are saved, overridden, and restored exactly.
            for (const [label, value] of [['flex', 'flex'], ['block', 'block'], ['none', 'none']]) {
              const el = new FakeElement('DIV', value, 'important');
              markHidden(el);
              assert(el.classList.contains('isp-hide'), 'important ' + label + ' gets class');
              expectDisplay(el, 'none', 'important', 'important ' + label + ' hidden');
              assert(el.getAttribute('data-isp-display-saved') === '1', 'important ' + label + ' saved marker');
              markHidden(el);
              expectDisplay(el, 'none', 'important', 'important ' + label + ' repeated hide');
              assert(el.getAttribute('data-isp-orig-display') === value, 'important ' + label + ' original value preserved');
              assert(el.getAttribute('data-isp-orig-display-priority') === 'important', 'important ' + label + ' original priority preserved');
              restoreHiddenElement(el);
              assert(!el.classList.contains('isp-hide'), 'important ' + label + ' class removed');
              assert(el.getAttribute('data-isp-display-saved') === null, 'important ' + label + ' saved marker removed');
              expectDisplay(el, value, 'important', 'important ' + label + ' restored');
              restoreHiddenElement(el);
              expectDisplay(el, value, 'important', 'important ' + label + ' repeated cleanup is safe');
            }

            // Match path restores original display before applying SurfSkin match classes.
            const matchEl = new FakeElement('TR', 'flex', 'important');
            markHidden(matchEl);
            markVisibleMatch(matchEl, 'normal');
            expectDisplay(matchEl, 'flex', 'important', 'match restores original inline display');
            assert(!matchEl.classList.contains('isp-hide'), 'match removes isp-hide');
            assert(matchEl.classList.contains('isp-match'), 'match adds isp-match');
            assert(matchEl.classList.contains('isp-normal'), 'match adds status class');

            // Cleanup through unmarkAll restores saved and untouched elements together.
            const saved = new FakeElement('DIV', 'flex', 'important');
            const untouched = new FakeElement('DIV', 'block', '');
            const grid = new FakeElement('TABLE', 'table', '');
            grid.classList.add('isp-grid-table');
            const doc = new FakeDocument([saved, untouched, grid]);
            markHidden(saved);
            markHidden(untouched);
            unmarkAll(doc);
            expectDisplay(saved, 'flex', 'important', 'unmarkAll restores important display');
            expectDisplay(untouched, 'block', '', 'unmarkAll restores normal display');
            assert(!saved.classList.contains('isp-hide'), 'unmarkAll removes saved isp-hide');
            assert(!untouched.classList.contains('isp-hide'), 'unmarkAll removes normal isp-hide');
            assert(!grid.classList.contains('isp-grid-table'), 'unmarkAll removes grid class');

            // A dynamically added element is untouched by cleanup of existing elements.
            const dynamic = new FakeElement('DIV', 'inline-flex', '');
            markHidden(saved);
            restoreHiddenElement(saved);
            assert(dynamic.classList.contains('isp-hide') === false, 'dynamic element stays untouched');
            expectDisplay(dynamic, 'inline-flex', '', 'dynamic element display untouched');

            // Legacy unsaved marker without saved state must not be blindly revealed.
            const legacy = new FakeElement('DIV', 'none', 'important');
            legacy.classList.add('isp-hide');
            restoreHiddenElement(legacy);
            assert(!legacy.classList.contains('isp-hide'), 'legacy class removed');
            expectDisplay(legacy, 'none', 'important', 'legacy marker stays hidden');

            console.log('JS_TEST_OK visibility');
        """.trimIndent()
        runNode(nodeJs)
    }
}
