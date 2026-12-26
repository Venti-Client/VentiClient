package dev.venti.modules.youtube;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.textures.GpuTexture;
import java.net.URI;
import java.util.Date;
import java.util.Locale;
import net.dimaskama.mcef.api.MCEFApi;
import net.dimaskama.mcef.api.MCEFBrowser;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.CefSettings;
import org.cef.handler.CefDisplayHandlerAdapter;
import org.cef.handler.CefResourceRequestHandler;
import org.cef.handler.CefResourceRequestHandlerAdapter;
import org.cef.misc.BoolRef;
import dev.venti.modules.visualiser.BassFeed;
import dev.venti.modules.visualiser.BassVisualiserModule;
import org.cef.handler.CefLifeSpanHandlerAdapter;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.handler.CefRequestHandlerAdapter;
import org.cef.network.CefCookie;
import org.cef.network.CefCookieManager;
import org.cef.network.CefRequest;

final class YoutubeVideo {
   static final int BASE_W = 1280;
   static final int BASE_H = 720;
   private static final YoutubeVideo INSTANCE = new YoutubeVideo();
   private static final String PREFIX = "VENTI:";
   private static final String CONSENT = """
      (() => {
        const pick = () => {
          const buttons = [...document.querySelectorAll('form button, button, [role=button], input[type=submit]')];
          const text = b => ((b.innerText || b.value || '') + ' ' + (b.getAttribute('aria-label') || '')).toLowerCase();
          const reject = buttons.find(b => /reject|decline|ablehnen|refuser|rechazar|rifiuta|weiger|odrzu|recusar/.test(text(b)));
          const accept = buttons.find(b => /accept|agree|akzeptieren|accepter|aceptar|accetta|accepteren|zaakceptuj|aceitar/.test(text(b)));
          const button = reject || accept;
          if (button) {
            button.click();
            return true;
          }
          return false;
        };
        if (!pick()) {
          let tries = 0;
          const timer = setInterval(() => { if (pick() || ++tries > 20) clearInterval(timer); }, 500);
        }
      })();
      """;
   private static final String ADBLOCK = """
      (() => {
        if (window.__ventiAds) return;
        window.__ventiAds = true;
        const keys = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams'];
        const prune = (o) => {
          if (o && typeof o === 'object') {
            for (const k of keys) if (k in o) delete o[k];
            if (o.playerResponse) prune(o.playerResponse);
          }
          return o;
        };
        const parse = JSON.parse;
        JSON.parse = function () { return prune(parse.apply(this, arguments)); };
        const json = Response.prototype.json;
        Response.prototype.json = function () { return json.apply(this, arguments).then(prune); };
        try {
          let current = window.ytInitialPlayerResponse ? prune(window.ytInitialPlayerResponse) : undefined;
          Object.defineProperty(window, 'ytInitialPlayerResponse', { configurable: true, get: () => current, set: (v) => { current = prune(v); } });
        } catch (e) {
          if (window.ytInitialPlayerResponse) prune(window.ytInitialPlayerResponse);
        }
        const addStyle = () => {
          if (document.getElementById('venti-ads') || !document.documentElement) return;
          const style = document.createElement('style');
          style.id = 'venti-ads';
          style.textContent = '.video-ads, .ytp-ad-module, .ytp-ad-overlay-container, #player-ads, ytd-ad-slot-renderer, ytd-enforcement-message-view-model { display: none !important; }';
          document.documentElement.appendChild(style);
        };
        setInterval(() => {
          addStyle();
          const p = document.getElementById('movie_player');
          const v = document.querySelector('video.html5-main-video');
          if (p && v && p.classList.contains('ad-showing')) {
            if (!v.__ventiAd) {
              v.__ventiAd = { muted: v.muted };
            }
            v.muted = true;
            v.playbackRate = 16;
            if (isFinite(v.duration) && v.duration > 0) v.currentTime = v.duration;
          } else if (v && v.__ventiAd) {
            v.muted = v.__ventiAd.muted;
            v.playbackRate = 1;
            v.__ventiAd = null;
          }
          document.querySelectorAll('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, button[id^="skip-button"]').forEach(b => b.click());
          const wall = document.querySelector('tp-yt-paper-dialog ytd-enforcement-message-view-model');
          if (wall) {
            wall.closest('tp-yt-paper-dialog').remove();
            document.querySelectorAll('tp-yt-iron-overlay-backdrop').forEach(e => e.remove());
            if (v && v.paused && !window.__ventiHold) v.play();
          }
        }, 250);
      })();
      """;
   private static final String HALT = "(()=>{window.__ventiHold=true;const p=document.getElementById('movie_player');try{p&&p.stopVideo&&p.stopVideo()}catch(e){}document.querySelectorAll('video').forEach(v=>{try{v.pause();v.removeAttribute('src');v.load()}catch(e){}})})()";
   private static final String[] AD_HOSTS ={"doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com", "/pagead/", "/api/stats/ads", "/get_midroll_", "/ptracking", "/youtubei/v1/player/ad_break"};
   private static final String SCRIPT = """
      (() => {
        if (!document.getElementById('venti-style')) {
          const style = document.createElement('style');
          style.id = 'venti-style';
          style.textContent = `
            html, body { overflow: hidden !important; background: #000 !important; }
            #movie_player { position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; z-index: 2147483646 !important; background: #000 !important; }
            #movie_player video { object-fit: contain !important; }
            #masthead-container, ytd-masthead, tp-yt-app-drawer, ytd-mini-guide-renderer, #secondary, #below, ytd-popup-container { display: none !important; }
          `;
          document.documentElement.appendChild(style);
          setTimeout(() => window.dispatchEvent(new Event('resize')), 300);
          setTimeout(() => window.dispatchEvent(new Event('resize')), 1500);
        }
        if (window.__venti) {
          return;
        }
        window.__venti = true;
        const hold = (e) => {
          const v = e.target;
          if (!window.__ventiHold || !v || v.tagName !== 'VIDEO') return;
          if (navigator.userActivation && navigator.userActivation.isActive) { window.__ventiHold = false; return; }
          v.pause();
          const p = document.getElementById('movie_player');
          if (p && p.pauseVideo) { try { p.pauseVideo(); } catch (x) {} }
        };
        document.addEventListener('play', hold, true);
        document.addEventListener('playing', hold, true);
        window.__ventiBassRead = async () => {
          const v = document.querySelector('video.html5-main-video') || document.querySelector('video');
          if (!v) return '';
          let a = window.__ventiAudio;
          if (!a) {
            const C = window.AudioContext || window.webkitAudioContext;
            if (!C) return '';
            const ctx = new C();
            try { await ctx.resume(); } catch (e) {}
            if (ctx.state !== 'running') { ctx.close(); return ''; }
            const an = ctx.createAnalyser();
            an.fftSize = 4096;
            an.smoothingTimeConstant = 0.45;
            an.connect(ctx.destination);
            a = window.__ventiAudio = { ctx, an, data: new Uint8Array(an.frequencyBinCount) };
          }
          if (a.ctx.state !== 'running') { try { await a.ctx.resume(); } catch (e) {} }
          if (v.__ventiNode !== a) {
            try { a.ctx.createMediaElementSource(v).connect(a.an); v.__ventiNode = a; } catch (e) { return ''; }
          }
          a.an.getByteFrequencyData(a.data);
          const n = a.data.length, rate = a.ctx.sampleRate, out = [];
          for (let i = 0; i < 32; i++) {
            const f0 = 30 * Math.pow(8000 / 30, i / 32), f1 = 30 * Math.pow(8000 / 30, (i + 1) / 32);
            const lo = Math.floor(f0 * n * 2 / rate), hi = Math.max(lo + 1, Math.ceil(f1 * n * 2 / rate));
            let m = 0;
            for (let k = lo; k < hi && k < n; k++) m = Math.max(m, a.data[k]);
            out.push(m);
          }
          return out.join(',');
        };
        let bassBusy = false;
        setInterval(async () => {
          if (!window.__ventiBassOn || bassBusy) return;
          bassBusy = true;
          try { const b = await window.__ventiBassRead(); if (b) console.log('VENTIBASS:' + b); } finally { bassBusy = false; }
        }, 40);
        let lastW = 0;
        setInterval(() => {
          const bump = document.querySelector('ytd-consent-bump-v2-lightbox, tp-yt-paper-dialog ytd-consent-bump-v2-renderer');
          if (bump) {
            const b = [...bump.querySelectorAll('button')].find(x => /reject|decline|ablehnen|refuser|rechazar/i.test((x.innerText || '') + (x.getAttribute('aria-label') || '')));
            if (b) b.click();
          }
          const label = x => ((x.innerText || x.textContent || '') + ' ' + (x.getAttribute('aria-label') || '')).toLowerCase();
          const press = x => { if (x && !x.__ventiPressed) { x.__ventiPressed = true; x.click(); setTimeout(() => { x.__ventiPressed = false; }, 3000); } };
          document.querySelectorAll('yt-playability-error-supported-renderers, ytd-player-error-message-renderer, yt-player-error-message-renderer, #error-screen, .ytp-error').forEach(box => {
            press([...box.querySelectorAll('button, tp-yt-paper-button, a[role=button]')].find(x => /i understand|proceed|watch anyway|play anyway|continue|ich verstehe|fortfahren|je comprends|continuer|entiendo|continuar|ho capito|procedi/.test(label(x))));
          });
          document.querySelectorAll('yt-confirm-dialog-renderer, ytmusic-you-there-renderer, ytd-popup-container tp-yt-paper-dialog').forEach(box => {
            if (!/still watching|video paused|continue watching|are you there|noch da|weiterschauen|toujours là|sigues ahí|ancora lì/.test(label(box))) return;
            press(box.querySelector('#confirm-button button, #confirm-button tp-yt-paper-button, #confirm-button') || [...box.querySelectorAll('button')].find(x => /yes|continue|ja|oui|sí/.test(label(x))));
          });
          const p = document.getElementById('movie_player');
          const v = document.querySelector('video.html5-main-video') || document.querySelector('video');
          if (innerWidth !== lastW) {
            lastW = innerWidth;
            window.dispatchEvent(new Event('resize'));
          }
          const d = p && p.getVideoData ? p.getVideoData() : {};
          const s = p && p.getPlayerState ? p.getPlayerState() : -1;
          const vol = p && p.getVolume ? (p.isMuted && p.isMuted() ? 0 : p.getVolume()) : 100;
          document.title = 'VENTI:' + JSON.stringify({
            videoId: d.video_id || '', title: d.title || '', channel: d.author || '',
            time: v ? v.currentTime : 0, duration: v && isFinite(v.duration) ? v.duration : 0,
            paused: v ? v.paused : true, ended: s === 0 || (v ? v.ended : false), volume: vol
          });
        }, 400);
      })();
      """;
   private MCEFApi.Initialization init;
   private MCEFBrowser browser;
   private CefBrowser cef;
   private boolean hooked;
   private volatile boolean bassSent;
   private boolean bassWanted;
   private String pendingUrl;
   private String error;
   private int width = BASE_W;
   private int height = BASE_H;
   private volatile YoutubeBridge.State state = YoutubeBridge.State.NONE;

   private YoutubeVideo() {
   }

   static YoutubeVideo get() {
      return INSTANCE;
   }

   boolean active() {
      return this.browser != null || this.pendingUrl != null;
   }

   YoutubeBridge.State state() {
      return this.browser == null ? YoutubeBridge.State.NONE : this.state;
   }

   String error() {
      return this.error;
   }

   String loadingText() {
      if (this.init == null || this.init.isDone()) {
         return null;
      }

      float percent = this.init.getPercentage();
      String step = switch (this.init.getStage()) {
         case DOWNLOADING -> "Downloading video player (one time)";
         case EXTRACTING -> "Unpacking video player";
         case INSTALL -> "Installing video player";
         default -> "Starting video player";
      };
      return percent >= 0.0F ? step + " " + Math.round(percent) + "%" : step + "...";
   }

   void play(String videoId) {
      this.error = null;
      String url = "https://www.youtube.com/watch?v=" + videoId;
      if (this.browser != null) {
         this.cef.loadURL(url);
         return;
      }

      this.pendingUrl = url;
      if (this.init == null) {
         try {
            this.init = MCEFApi.initialize();
         } catch (Throwable t) {
            this.error = "Video player couldn't start";
            this.pendingUrl = null;
         }
      }
   }

   void tick() {
      if (this.cef != null) {
         boolean want = BassVisualiserModule.wantsYoutube();
         if (want != this.bassWanted || !this.bassSent) {
            this.bassWanted = want;
            this.bassSent = true;
            this.cef.executeJavaScript("window.__ventiBassOn = " + want + ";", this.cef.getURL(), 0);
         }
      }

      if (this.pendingUrl == null || this.browser != null || this.init == null) {
         return;
      }

      if (this.init.getFuture().isCompletedExceptionally()) {
         this.error = "Video player download failed";
         this.pendingUrl = null;
         return;
      }

      if (!this.init.isDone()) {
         return;
      }

      try {
         MCEFApi api = this.init.getFuture().join();
         skipConsent();
         this.browser = api.createBrowser(this.pendingUrl, false);
         this.browser.resize(this.width, this.height);
         this.cef = this.browser.getCefBrowser();
         this.hook(this.cef.getClient());
         this.pendingUrl = null;
      } catch (Throwable t) {
         this.error = "Video player couldn't start";
         this.pendingUrl = null;
         this.stop();
      }
   }

   void resize(int w, int h) {
      w = Math.max(320, w);
      h = Math.max(180, h);
      if (w != this.width || h != this.height) {
         this.width = w;
         this.height = h;
         if (this.browser != null) {
            this.browser.resize(w, h);
         }
      }
   }

   int width() {
      return this.width;
   }

   int height() {
      return this.height;
   }

   MCEFBrowser browser() {
      return this.browser;
   }

   int textureId() {
      if (this.browser == null) {
         return 0;
      }

      GpuTexture texture = this.browser.getTexture();
      return texture instanceof GlTexture gl ? gl.glId() : 0;
   }

   void control(String action, double value) {
      if (this.cef == null) {
         return;
      }

      String js = switch (action) {
         case "toggle" -> "(()=>{const p=document.getElementById('movie_player');const v=document.querySelector('video.html5-main-video')||document.querySelector('#movie_player video');const st=p&&p.getPlayerState?p.getPlayerState():(v&&!v.paused?1:2);if(st===1||st===3){window.__ventiHold=true;p&&p.pauseVideo?p.pauseVideo():v&&v.pause()}else{window.__ventiHold=false;p&&p.playVideo?p.playVideo():v&&v.play()}})()";
         case "pause" -> "(()=>{window.__ventiHold=true;const p=document.getElementById('movie_player');const v=document.querySelector('video.html5-main-video');p&&p.pauseVideo?p.pauseVideo():v&&v.pause()})()";
         case "skip" -> "(()=>{const v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.currentTime=Math.max(0,Math.min((isFinite(v.duration)?v.duration:1e9)-0.1,v.currentTime+(" + value + ")))}})()";
         case "seek" -> "(()=>{const p=document.getElementById('movie_player');p&&p.seekTo?p.seekTo(" + value + ",true):(document.querySelector('video.html5-main-video').currentTime=" + value + ")})()";
         case "volume" -> "(()=>{const p=document.getElementById('movie_player');if(p&&p.setVolume){if(p.isMuted&&p.isMuted())p.unMute();p.setVolume(" + Math.round(value) + ")}})()";
         case "next" -> "(()=>{window.__ventiHold=false;const p=document.getElementById('movie_player');p&&p.nextVideo?p.nextVideo():document.querySelector('.ytp-next-button')?.click()})()";
         case "prev" -> "(()=>{window.__ventiHold=false;const v=document.querySelector('video.html5-main-video');if(v&&v.currentTime>3){v.currentTime=0}else{history.back()}})()";
         default -> null;
      };
      if (js != null) {
         this.cef.executeJavaScript(js, this.cef.getURL(), 0);
      }
   }

   void stop() {
      MCEFBrowser old = this.browser;
      CefBrowser oldCef = this.cef;
      this.browser = null;
      this.cef = null;
      if (oldCef != null) {
         try {
            oldCef.executeJavaScript(HALT, oldCef.getURL(), 0);
            oldCef.stopLoad();
            oldCef.setCloseAllowed();
         } catch (Throwable ignored) {
         }
      }

      if (old != null) {
         try {
            old.close();
         } catch (Throwable ignored) {
         }
      }

      this.pendingUrl = null;
      this.state = YoutubeBridge.State.NONE;
   }

   private static void skipConsent() {
      try {
         CefCookieManager cookies = CefCookieManager.getGlobalManager();
         Date now = new Date();
         Date expires = new Date(now.getTime() + 400L * 24L * 60L * 60L * 1000L);
         cookies.setCookie("https://www.youtube.com", new CefCookie("SOCS", "CAI", ".youtube.com", "/", true, false, now, now, true, expires));
         cookies.setCookie("https://www.google.com", new CefCookie("SOCS", "CAI", ".google.com", "/", true, false, now, now, true, expires));
      } catch (Throwable ignored) {
      }
   }

   private void hook(CefClient client) {
      if (this.hooked) {
         return;
      }

      this.hooked = true;
      client.addLoadHandler(new CefLoadHandlerAdapter() {
         @Override
         public void onLoadStart(CefBrowser browser, CefFrame frame, CefRequest.TransitionType type) {
            if (browser == YoutubeVideo.this.cef && frame.isMain() && YoutubeModule.adsBlocked()) {
               browser.executeJavaScript(ADBLOCK, browser.getURL(), 0);
            }
         }

         @Override
         public void onLoadEnd(CefBrowser browser, CefFrame frame, int status) {
            if (browser == YoutubeVideo.this.cef && frame.isMain()) {
               String url = browser.getURL();
               if (url != null && url.contains("consent.")) {
                  browser.executeJavaScript(CONSENT, url, 0);
               } else {
                  if (YoutubeModule.adsBlocked()) {
                     browser.executeJavaScript(ADBLOCK, url, 0);
                  }

                  browser.executeJavaScript(SCRIPT, url, 0);
                  YoutubeVideo.this.bassSent = false;
               }
            }
         }
      });
      client.addDisplayHandler(new CefDisplayHandlerAdapter() {
         @Override
         public boolean onConsoleMessage(CefBrowser browser, CefSettings.LogSeverity level, String message, String source, int line) {
            if (message != null && message.startsWith("VENTIBASS:")) {
               BassFeed.submitBytes(BassFeed.Source.YOUTUBE, message.substring(10));
               return true;
            }

            return false;
         }

         @Override
         public void onTitleChange(CefBrowser browser, String title) {
            if (browser == YoutubeVideo.this.cef && title != null && title.startsWith(PREFIX)) {
               YoutubeVideo.this.readState(title.substring(PREFIX.length()));
            }
         }
      });
      client.addRequestHandler(new CefRequestHandlerAdapter() {
         @Override
         public boolean onBeforeBrowse(CefBrowser browser, CefFrame frame, CefRequest request, boolean gesture, boolean redirect) {
            return browser == YoutubeVideo.this.cef && frame.isMain() && !allowed(request.getURL());
         }

         @Override
         public CefResourceRequestHandler getResourceRequestHandler(CefBrowser browser, CefFrame frame, CefRequest request, boolean navigation, boolean download, String initiator, BoolRef disable) {
            if (browser == YoutubeVideo.this.cef && YoutubeModule.adsBlocked() && isAd(request.getURL())) {
               return BLOCK;
            }

            return null;
         }
      });
      client.addLifeSpanHandler(new CefLifeSpanHandlerAdapter() {
         @Override
         public boolean onBeforePopup(CefBrowser browser, CefFrame frame, String url, String name) {
            return browser == YoutubeVideo.this.cef;
         }
      });
   }

   private void readState(String json) {
      try {
         JsonObject o = JsonParser.parseString(json).getAsJsonObject();
         this.state = new YoutubeBridge.State(
            true,
            o.get("videoId").getAsString(),
            o.get("title").getAsString(),
            o.get("channel").getAsString(),
            o.get("time").getAsDouble(),
            o.get("duration").getAsDouble(),
            o.get("paused").getAsBoolean(),
            o.get("ended").getAsBoolean(),
            o.get("volume").getAsDouble()
         );
      } catch (RuntimeException ignored) {
      }
   }

   private static final CefResourceRequestHandler BLOCK = new CefResourceRequestHandlerAdapter() {
      @Override
      public boolean onBeforeResourceLoad(CefBrowser browser, CefFrame frame, CefRequest request) {
         return true;
      }
   };

   private static boolean isAd(String url) {
      if (url == null) {
         return false;
      }

      for (String part : AD_HOSTS) {
         if (url.contains(part)) {
            return true;
         }
      }

      return false;
   }

   private static boolean allowed(String url) {
      try {
         String host = URI.create(url).getHost();
         if (host == null) {
            return false;
         }

         host = host.toLowerCase(Locale.ROOT);
         return host.equals("youtube.com") || host.endsWith(".youtube.com") || host.endsWith(".google.com") || host.equals("google.com");
      } catch (RuntimeException e) {
         return false;
      }
   }
}
