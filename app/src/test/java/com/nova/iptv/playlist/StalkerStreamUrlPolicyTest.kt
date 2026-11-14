package com.nova.iptv.playlist

import com.nova.iptv.data.playlist.stalker.StalkerStreamUrlPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StalkerStreamUrlPolicyTest {
    @Test
    fun rejectsLocalhostSpellingsWithoutDns() {
        rejects(
            "http://localhost/ch/123",
            "http://LOCALHOST/ch/123",
            "http://localhost./ch/123",
            "http://portal.localhost/ch/123",
            "http://%6cocalhost/ch/123",
        )
    }

    @Test
    fun rejectsWholeIpv4LoopbackRange() {
        rejects(
            "http://127.0.0.1/ch/123",
            "http://127.0.0.2/ch/123",
            "http://127.42.10.5:8080/ch/123",
            "http://127.255.255.255/ch/123",
            "http://127.0.0.1./ch/123",
        )
    }

    @Test
    fun rejectsIpv6LoopbackIncludingExpandedAndMappedForms() {
        rejects(
            "http://[::1]/ch/123",
            "https://[0:0:0:0:0:0:0:1]:8443/ch/123",
            "http://[0000:0000:0000:0000:0000:0000:0000:0001]/ch/123",
            "http://[::ffff:127.0.0.1]/ch/123",
            "http://[::ffff:7f00:2]/ch/123",
        )
    }

    @Test
    fun rejectsAmbiguousNumericHostsAndWildcardPlaceholders() {
        rejects(
            "http://127.1/ch/123",
            "http://2130706433/ch/123",
            "http://0177.0.0.1/ch/123",
            "http://0x7f000001/ch/123",
            "http://0x7f.0.0.1/ch/123",
            "http://0.0.0.0/ch/123",
            "http://[::]/ch/123",
        )
    }

    @Test
    fun rejectsInvalidHttpUrlsAndUnstrippedCommands() {
        rejects(
            "", "http://", "https://?query", "file:///video.ts", "ftp://example.com/video.ts",
            "ffmpeg http://example.com/video.ts", "https://example.com:99999/video.ts",
            "http://[not-an-ipv6-address]/video.ts",
        )
    }

    @Test
    fun acceptsRealExternalAndPrivateLanStreams() {
        accepts(
            "https://stream.example.com/live/123.ts?token=example",
            "http://192.168.1.10:8080/live.ts",
            "http://10.0.0.10/live.ts",
            "http://172.16.1.10/live.ts",
            "http://192.0.2.1/live.ts",
            "http://[2001:db8::1]:8080/live.ts",
            "http://[fd00::1]/live.ts",
            "http://[::ffff:192.168.1.10]/live.ts",
            "http://provider.local/live.ts",
            "http://localhost.example.com/live.ts",
            "https://stream.example.com./live.ts",
        )
    }

    private fun rejects(vararg urls: String) = urls.forEach {
        assertFalse("Must reject $it", StalkerStreamUrlPolicy.isValid(it))
    }

    private fun accepts(vararg urls: String) = urls.forEach {
        assertTrue("Must accept $it", StalkerStreamUrlPolicy.isValid(it))
    }
}
