package com.nova.iptv.ui.vod

/**
 * Official YouTube IFrame Player HTML (no stream extraction, no YouTube app).
 * Video ids are sanitized before they are interpolated into the page.
 */
object TrailerEmbed {
    private val idPattern = Regex("^[A-Za-z0-9_-]{6,20}$")

    fun sanitizeVideoId(raw: String?): String? {
        val id = raw?.trim().orEmpty()
        return id.takeIf { idPattern.matches(it) }
    }

    fun html(videoId: String): String {
        val id = sanitizeVideoId(videoId) ?: return ""
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1"/>
              <style>
                html,body{margin:0;background:#000;height:100%;width:100%;overflow:hidden}
                #player{position:absolute;inset:0}
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script>
                var player = null;
                function onYouTubeIframeAPIReady() {
                  player = new YT.Player('player', {
                    width: '100%',
                    height: '100%',
                    videoId: '$id',
                    playerVars: {
                      autoplay: 1,
                      controls: 0,
                      rel: 0,
                      modestbranding: 1,
                      playsinline: 1,
                      fs: 0,
                      disablekb: 1,
                      iv_load_policy: 3,
                      origin: 'https://www.youtube.com'
                    },
                    events: {
                      onReady: function (e) { e.target.playVideo(); }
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
              </script>
              <script src="https://www.youtube.com/iframe_api"></script>
            </body>
            </html>
        """.trimIndent()
    }
}
