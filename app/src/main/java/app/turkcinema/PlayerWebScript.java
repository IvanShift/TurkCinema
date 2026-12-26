package app.turkcinema;

/** Inspect only the current embed document. A nested cross-origin player keeps its own controls. */
final class PlayerWebScript {
    private PlayerWebScript() {}

    // Use the same guard for polling and for each command: an ad may begin between them.
    private static final String COMMON = """
            (function(){
              var ads='.jw-flag-ads,.jw-flag-ads-vast,.jw-flag-ads-ima,.jw-flag-ads-vpaid,'+
                  '.jwplayer .jw-skip,.vjs-ad-playing,#vpaid_video,#vpaid_iframe,#vpaid_div iframe,'+
                  '#vpaid_div video,#yandex-container #yandex-video,.ima-ad-container video,.ima-ad-container .ima-controls-div,'+
                  'button.skip_adv,[role="button"].skip_adv';
              function visible(el){
                var r=el.getBoundingClientRect();
                if(r.width<=0||r.height<=0||r.right<=0||r.bottom<=0||
                    r.left>=innerWidth||r.top>=innerHeight)return false;
                for(var p=el;p;p=p.parentElement){
                  var s=getComputedStyle(p);
                  if(p.hidden||s.display==='none'||s.visibility!=='visible'||+s.opacity===0)return false;
                }
                return true;
              }
              function first(selector){
                var list=document.querySelectorAll(selector);
                for(var i=0;i<list.length&&i<12;i++)if(visible(list[i]))return list[i];
                return null;
              }
              var ad=first(ads),v=null,content=false;
              if(!ad){
                var videos=document.querySelectorAll('video');
                for(var i=0;i<videos.length&&i<8;i++){
                  var candidate=videos[i];
                  if(candidate.closest(ads+',#vpaid_div,.ima-ad-container'))continue;
                  content=true;
                  if(visible(candidate)){v=candidate;break;}
                }
              }
              // PlayerJS renders controls in custom elements. Scope both labels to this video.
              var player=v&&v.closest('pjsdiv'),controls;
              function playerControl(label,button){
                for(var i=controls.length-1;i>=0&&i>=controls.length-256;i--){
                  var el=controls[i];
                  if(!label.test((el.textContent||'').trim())||!visible(el)||
                      !label.test((el.innerText||'').trim()))continue;
                  if(!button)return el;
                  // The skip text can be a child of a button that still shows a countdown.
                  while(el.parentElement!==player&&el.parentElement.matches('pjsdiv')&&
                      (getComputedStyle(el.parentElement).cursor==='pointer'||
                       el.parentElement.getAttribute('role')==='button'))el=el.parentElement;
                  var cursor=getComputedStyle(el).cursor;
                  if(cursor==='pointer'||(el.getAttribute('role')==='button'&&
                      (cursor==='auto'||cursor==='default')))return el;
                }
                return null;
              }
              if(player){
                while(player.parentElement&&player.parentElement.matches('pjsdiv'))player=player.parentElement;
                controls=player.querySelectorAll('pjsdiv');
                ad=playerControl(/^реклама\\s*[·•]\\s*\\d{1,2}\\s+из\\s+\\d{1,2}$/i,false);
              }
            """;

    private static final String POLL = """
              function clickable(el){
                if(!el||el.disabled||getComputedStyle(el).pointerEvents==='none'||
                    el.closest('a,[href],form,[role="link"],[disabled],[aria-disabled="true"],'+
                      '[aria-hidden="true"],[inert],.disabled,.jw-disabled,.vjs-disabled')||
                    el.querySelector('a,[href],[role="link"]'))return false;
                var r=el.getBoundingClientRect();
                var hit=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);
                return hit&&el.contains(hit);
              }
              if(ad){
                if(skipAds){
                  var b=player?playerControl(/^пропустить$/i,true):
                      first('.jwplayer .jw-skip.jw-skippable,button.skip_adv,[role="button"].skip_adv,'+
                      '.vjs-ad-playing button.vjs-skip-ad,.ima-ad-container button.ima-ad-skip-button');
                  if(clickable(b)){
                    var label=(b.innerText||'').trim(),aria=b.getAttribute('aria-label')||'';
                    var skip=/^(skip( ads?)?|пропустить( рекламу| ролик)?|reklamı geç)$/i;
                    if(skip.test(label||aria)&&(!aria||skip.test(aria))&&
                        !/\\d/.test((b.textContent||'')+(b.title||'')))b.click();
                  }
                }
                return ['ad'];
              }
              if(v&&v.error)return ['error'];
              if(v&&v.readyState){
                var src=v.duration>120&&!v.mediaKeys&&v.currentSrc||'';
                if(src.length>1400||src.indexOf('https://')!==0)src='';
                return [v.currentTime,v.duration,!v.paused,v.ended,v.seeking,v.readyState,src];
              }
              if(!v){
                var frames=document.querySelectorAll('iframe');
                for(var j=0;j<frames.length&&j<12;j++){
                  var frame=frames[j],r=frame.getBoundingClientRect();
                  if(Math.min(r.right,innerWidth)-Math.max(r.left,0)>innerWidth/2&&
                     Math.min(r.bottom,innerHeight)-Math.max(r.top,0)>innerHeight/2&&visible(frame))
                    return ['nested'];
                }
              }
              var play=first('.jwplayer.jw-state-idle .jw-icon-display,'+
                  '.video-js:not(.vjs-has-started) .vjs-big-play-button,.plyr--stopped .plyr__control--overlaid');
              var canStart=clickable(play);
              if(tryStart&&(!v||(v.paused&&!v.ended&&!v.seeking))){
                var once=Symbol.for('app.turkcinema.startRequested');
                if(play){
                  if(!play[once]&&canStart){play[once]=true;play.click();}
                }else if(v&&!v[once]&&(v.currentSrc||v.src||v.querySelector('source[src]'))){
                  v[once]=true;
                  try{
                    var started=v.play();
                    if(started&&started.catch)started.catch(function(){v[once]=false;});
                  }catch(e){v[once]=false;}
                }
              }
              if(v||canStart)return ['waiting'];
              if(first('.jwplayer .jw-preview,.video-js .vjs-poster,.plyr__poster,.fp-splash'))return ['poster'];
              if(content)return ['waiting'];
              return ['page',document.title.slice(0,96),document.body?(document.body.innerText||'').slice(0,256):''];
            })()
            """;

    static String snapshot(boolean skipAds, boolean tryStart) {
        return COMMON + "var skipAds=" + skipAds + ",tryStart=" + tryStart + ";\n" + POLL;
    }

    // The caller supplies a fixed app command, never text from a page.
    static String video(String action) {
        return COMMON + "if(ad||!v||!v.readyState||v.error)return null;" + action + "})()";
    }
}
