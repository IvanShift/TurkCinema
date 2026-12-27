package app.turkcinema.sources;

import app.turkcinema.Models.Stream;
import org.json.JSONObject;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** Kodik needs its original site as the parent document. Never open it as a standalone page. */
public final class KodikEmbed {
    private static final Pattern MANIFEST = Pattern.compile(
            "/[a-zA-Z0-9_-]+/[a-zA-Z0-9_-]+/[a-zA-Z0-9_-]+(?::[a-zA-Z0-9_-]+)?/"
                    + "(360|480|720|1080)\\.mp4:hls:manifest\\.m3u8");
    private final HttpUrl frame;

    private KodikEmbed(HttpUrl frame) { this.frame = frame; }

    static KodikEmbed forStream(Stream stream, String parentHost) {
        if (!stream.web || !Pages.onSite(parentHost, stream.referer)) return null;
        HttpUrl frame = Pages.https(stream.url), parent = Pages.https(stream.referer);
        if (parent == null || !parent.encodedPath().startsWith("/serialy/")
                || frame == null || !frame.host().equals(Kodik.HOST) || !frame.encodedPath().startsWith("/serial/")
                || !selected(frame, "season") || !selected(frame, "episode")) return null;
        return new KodikEmbed(frame);
    }

    private static boolean selected(HttpUrl url, String key) {
        List<String> values = url.queryParameterValues(key);
        return values.size() == 1 && values.get(0) != null && MediaLinks.positive(values.get(0)) > 0;
    }

    /** Keep the actual provider iframe and change only its public episode selector. */
    public String prepare() {
        return """
                (function(target){
                  var wanted=new URL(target), frames=document.querySelectorAll('iframe[src]');
                  for(var i=0;i<frames.length;i++){
                    var f=frames[i], src=new URL(f.src);
                    if(src.origin!==wanted.origin||src.pathname!==wanted.pathname)continue;
                    if(f.dataset.tvEpisode!==target){
                      f.dataset.tvEpisode=target;
                      f.onload=function(){f.dataset.tvReady='1';};
                      f.allow='autoplay; fullscreen';
                      f.style.cssText='position:fixed!important;inset:0!important;top:0;left:0;'+
                        'width:100vw!important;height:100vh!important;border:0!important;z-index:2147483647!important';
                      document.body.appendChild(f);
                      document.documentElement.style.overflow='hidden';
                      f.src=target;
                      return false;
                    }
                    return f.dataset.tvReady==='1'&&f.src===target&&
                      document.elementFromPoint(innerWidth/2,innerHeight/2)===f;
                  }
                  return false;
                })(
                """ + JSONObject.quote(frame.toString()) + ")";
    }

    /** Only use the exact episode HLS request from this embedded player, never a guessed URL. */
    public Stream media(String address, String origin) {
        if (origin == null || address == null || address.length() > 2048) return null;
        HttpUrl source = Pages.https(origin), url = Pages.https(address);
        if (source == null || !source.host().equals(frame.host()) || url == null
                || !url.host().endsWith(".solodcdn.com") || url.query() != null || url.fragment() != null
                || !MediaLinks.allowedMedia("solodcdn.com", url)) return null;
        Matcher manifest = MANIFEST.matcher(url.encodedPath());
        if (!manifest.matches()) return null;
        return new Stream(address, "https://" + frame.host() + "/", false, manifest.group(1) + "p");
    }
}
