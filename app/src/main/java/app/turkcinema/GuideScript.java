package app.turkcinema;

/** Remote keys for reading a long page. WebView alone moves one text line per press. */
final class GuideScript {
    private GuideScript() {}

    /**
     * Up and Down step to the next visible link of the chapter, or scroll a third of the screen when there is none.
     * The links to the neighboring chapters follow the text. The header and side menus keep the behavior of WebView.
     */
    static final String KEYS = """
            (() => {
                if (window.turkCinemaKeys) return;
                window.turkCinemaKeys = true;
                addEventListener('keydown', event => {
                    const step = event.key === 'ArrowDown' ? 1 : event.key === 'ArrowUp' ? -1 : 0;
                    const active = document.activeElement || document.body;
                    const inside = active !== document.body;
                    if (!step || inside && !active.closest('article, .md-footer__inner')) return;
                    const header = document.querySelector('header');
                    const top = header ? Math.max(0, header.getBoundingClientRect().bottom) : 0;
                    const bottom = innerHeight;
                    const from = inside ? active.getBoundingClientRect() : null;
                    const seen = from && from.bottom > top && from.top < bottom;
                    const edge = seen ? (step > 0 ? from.bottom : from.top) : step > 0 ? top : bottom;
                    let next = null, best = Infinity;
                    for (const link of document.querySelectorAll(
                            'article a[href]:not(.headerlink), a.md-footer__link')) {
                        const box = link.getBoundingClientRect();
                        if (!box.width || box.top < top || box.bottom > bottom) continue;
                        const gap = step > 0 ? box.top - edge : edge - box.bottom;
                        if (gap < -2) continue;
                        // The nearest line wins, then the link right above or below.
                        const score = Math.round(gap) * 10000 + Math.abs(box.left - (seen ? from.left : 0));
                        if (score < best) { best = score; next = link; }
                    }
                    const page = document.scrollingElement;
                    const room = step > 0 ? page.scrollHeight - bottom - page.scrollTop : page.scrollTop;
                    if (!next && room < 1) return;
                    event.preventDefault();
                    if (next) next.focus();
                    else scrollBy({ top: step * bottom * 0.33, behavior: event.repeat ? 'auto' : 'smooth' });
                }, true);
            })()
            """;
}
