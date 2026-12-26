// Run from the project root with JDK 17 on PATH: node scripts/test-player-web-script.mjs
// Compile the production Java generator, then run its actual output against small DOM fixtures.
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

mkdirSync('.tools', { recursive: true });
const tmp = mkdtempSync('.tools/web-script-');
const probe = join(tmp, 'Probe.java');
writeFileSync(probe, `
package app.turkcinema;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
public class Probe {
    public static void main(String[] args) {
        for (String js : new String[] {
            PlayerWebScript.snapshot(false, false), PlayerWebScript.snapshot(true, false),
            PlayerWebScript.snapshot(false, true), PlayerWebScript.snapshot(true, true),
            PlayerWebScript.video("v.currentTime=42;")
        }) System.out.println(Base64.getEncoder().encodeToString(js.getBytes(StandardCharsets.UTF_8)));
    }
}
`);
execFileSync('javac', ['-encoding', 'UTF-8', '-d', tmp, probe,
    'app/src/main/java/app/turkcinema/PlayerWebScript.java']);
const scripts = execFileSync('java', ['-cp', tmp, 'app.turkcinema.Probe'], { encoding: 'utf8' })
    .trim().split(/\r?\n/).map(line => new Function('document', 'getComputedStyle', 'innerWidth', 'innerHeight',
        'return ' + Buffer.from(line, 'base64').toString('utf8')));
const [poll, skip, start, both, seek] = scripts;

// Each fixture declares which selectors it matches. No external pages or scripts are loaded.
function node(selectors, properties = {}) {
    return {
        selectors: selectors.split(','), clicks: 0, plays: 0,
        matches(css) { return css.split(',').some(s => this.selectors.includes(s)); },
        closest(css) { return this.matches(css) ? this : this.parentElement?.closest(css); },
        querySelector(css) { return this.child?.matches(css) ? this.child : null; },
        getBoundingClientRect() { return { left: 0, top: 0, width: 200, height: 80, right: 200, bottom: 80 }; },
        getAttribute(key) { return this[key] || null; },
        contains(hit) { return hit === this; },
        click() { this.clicks++; },
        play() { this.plays++; return Promise.resolve(); },
        ...properties
    };
}
function run(fn, ...elements) {
    const doc = {
        title: '404 Not Found', body: { innerText: 'Missing' },
        querySelectorAll: css => elements.filter(el => el.matches(css)),
        elementFromPoint: () => elements.find(el => !el.covered)
    };
    return fn(doc, el => ({ opacity: '1', visibility: 'visible', ...el.style }), 1280, 720);
}
const movie = node('video', { readyState: 3, currentTime: 12, duration: 4800, paused: false,
    ended: false, seeking: false });
const ad = node('.jw-flag-ads');
const button = '.jwplayer .jw-skip,.jwplayer .jw-skip.jw-skippable';
const skipButton = node(button, { innerText: 'Пропустить рекламу' });
assert.deepEqual(run(poll, skipButton, ad, movie), ['ad']);
assert.equal(skipButton.clicks, 0);
assert.deepEqual(run(skip, skipButton, ad, movie), ['ad']);
assert.equal(skipButton.clicks, 1);
const customSkip = node('[role="button"].skip_adv', { 'aria-label': 'Skip ad' });
assert.deepEqual(run(skip, customSkip, movie), ['ad']);
assert.equal(customSkip.clicks, 1);
for (const props of [
    { disabled: true }, { hidden: true }, { covered: true }, { style: { pointerEvents: 'none' } },
    { parentElement: node('a') }, { child: node('[href]') }, { parentElement: node('[aria-disabled="true"]') },
    { parentElement: node('div', { style: { opacity: '0' } }) },
    { innerText: 'Skip in 5' }, { textContent: '5' }, { 'aria-label': 'Skip ad in 5 seconds' },
    { innerText: 'Continue' }, { innerText: 'Skip intro' }
]) {
    const control = node(button, { innerText: 'Skip ad', ...props });
    assert.deepEqual(run(both, control, ad, movie), ['ad']);
    assert.equal(control.clicks, 0);
}
for (const marker of [ad, node('.vjs-ad-playing'), node('#vpaid_video'), node('.ima-ad-container video'),
    node('#yandex-container #yandex-video')]) {
    assert.deepEqual(run(poll, marker, movie), ['ad']);
    run(seek, marker, movie);
    assert.equal(movie.currentTime, 12);
}
const hidden = node('video', { hidden: true, error: true });
assert.deepEqual(run(both, hidden, node('.jw-flag-ads', { hidden: true }), movie), [12, 4800, true, false, false, 3, '']);
assert.deepEqual(run(poll, { ...movie, readyState: 1 }), [12, 4800, true, false, false, 1, '']);
const currentSrc = 'https://cdn.example/movie.m3u8';
assert.equal(run(poll, { ...movie, currentSrc })[6], currentSrc);
assert.equal(run(poll, { ...movie, currentSrc, mediaKeys: {} })[6], '');
assert.equal(run(poll, { ...movie, currentSrc, duration: 30 })[6], '');
assert.equal(run(poll, { ...movie, currentSrc: 'blob:https://cdn.example/fake' })[6], '');
run(seek, hidden, movie);
assert.equal(movie.currentTime, 42);
assert.equal(movie.plays, 0);
assert.deepEqual(run(poll, node('video', { error: true })), ['error']);
assert.deepEqual(run(poll), ['page', '404 Not Found', 'Missing']);
const poster = node('.jwplayer .jw-preview');
assert.deepEqual(run(poll, poster), ['poster']);

const play = node('.jwplayer.jw-state-idle .jw-icon-display');
const frame = (width, height, left = 0) => node('iframe', {
    getBoundingClientRect: () => ({ left, top: 0, right: left + width, bottom: height, width, height })
});
const big = frame(1200, 680);
assert.deepEqual(run(both, play, poster, frame(200, 80), big), ['nested']);
assert.equal(play.clicks, 0);
assert.deepEqual(run(skip, ad, big), ['ad']);
assert.deepEqual(run(poll, hidden, big), ['nested']);
assert.deepEqual(run(poll, movie, big), [42, 4800, true, false, false, 3, '']);
for (const other of [frame(640, 720), frame(1280, 360), frame(1280, 720, 900), { ...big, hidden: true }]) {
    assert.deepEqual(run(start, other, poster), ['poster']);
}
assert.deepEqual(run(start, { ...play, disabled: true }, poster), ['poster']);
assert.deepEqual(run(poll, play, poster), ['waiting']);
const waiting = node('video', { paused: true, src: 'https://cdn.example/movie.mp4' });
assert.deepEqual(run(skip, play, waiting), ['waiting']);
assert.equal(play.clicks, 0);
assert.deepEqual(run(both, play, ad, waiting), ['ad']);
assert.equal(play.clicks, 0);
for (let i = 0; i < 2; i++) assert.deepEqual(run(start, play, waiting), ['waiting']);
assert.equal(play.clicks, 1);
assert.equal(waiting.plays, 0);
for (let i = 0; i < 2; i++) assert.deepEqual(run(start, waiting), ['waiting']);
assert.equal(waiting.plays, 1);
const rejected = node('video', { paused: true, src: 'https://cdn.example/movie.mp4',
    play() { this.plays++; return Promise.reject(new Error('Not ready')); } });
run(start, rejected);
await Promise.resolve();
run(start, rejected);
assert.equal(rejected.plays, 2);
const link = node('.jwplayer.jw-state-idle .jw-icon-display,a');
run(start, link);
assert.equal(link.clicks, 0);
console.log('PlayerWebScript DOM fixtures passed.');
