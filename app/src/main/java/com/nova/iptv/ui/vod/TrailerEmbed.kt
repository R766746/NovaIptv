package com.nova.iptv.ui.vod

import com.nova.iptv.data.player.TrailerIds

/** Official YouTube IFrame HTML. Video ids are sanitized before interpolation. */
object TrailerEmbed {
    fun sanitizeVideoId(raw: String?): String? = TrailerIds.sanitizeVideoId(raw)

    fun sanitizeDirectUrl(raw: String?): String? = TrailerIds.sanitizeDirectUrl(raw)

    /**
     * Player HTML for the YouTube IFrame API.
     *
     * [touch] keeps YouTube's own controls on screen and leaves the keyboard enabled, which is what
     * a phone or tablet needs: the embed's buttons are then the touch transport, instead of the
     * TV overlay's remote-key plumbing (which drives `togglePlay` / `seekBy` from D-pad events).
     */
    fun html(videoId: String, touch: Boolean = false): String {
        val id = TrailerIds.sanitizeVideoId(videoId) ?: return ""
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1"/>
              <meta name="referrer" content="strict-origin-when-cross-origin"/>
              <style>
                html,body{margin:0;background:#000;height:100%;width:100%;overflow:hidden}
                #player{position:absolute;inset:0}
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script>
                var player = null;
                window.__ytErr = null;
                function onYouTubeIframeAPIReady() {
                  player = new YT.Player('player', {
                    width: '100%',
                    height: '100%',
                    videoId: '$id',
                    host: 'https://www.youtube-nocookie.com',
                    playerVars: {
                      autoplay: 1,
                      controls: ${if (touch) 1 else 0},
                      rel: 0,
                      modestbranding: 1,
                      playsinline: 1,
                      enablejsapi: 1,
                      fs: 0,
                      disablekb: ${if (touch) 0 else 1},
                      iv_load_policy: 3,
                      origin: 'https://www.youtube-nocookie.com'
                    },
                    events: {
                      onReady: function (e) { e.target.playVideo(); },
                      onError: function (e) { window.__ytErr = e && e.data != null ? e.data : 1; }
                    }
                  });
                }
                function togglePlay() {
                  if (!player || !player.getPlayerState) return;
                  if (player.getPlayerState() === 1) player.pauseVideo();
                  else player.playVideo();
                }
                function seekBy(delta) {
                  if (!player || !player.getCurrentTime) return;
                  var next = Math.max(0, player.getCurrentTime() + delta);
                  player.seekTo(next, true);
                }
                function hasPlayer() { return !!(player && player.getPlayerState); }
                function playbackOk() {
                  if (!player || !player.getPlayerState) return false;
                  var s = player.getPlayerState();
                  return s === 1 || s === 2 || s === 3;
                }
                function hadError() {
                  if (window.__ytErr != null) return true;
                  var t = (document.body && document.body.innerText) || '';
                  return /unavailable|error code|152|153/i.test(t);
                }
              </script>
              <script src="https://www.youtube.com/iframe_api"></script>
            </body>
            </html>
        """.trimIndent()
    }
}
