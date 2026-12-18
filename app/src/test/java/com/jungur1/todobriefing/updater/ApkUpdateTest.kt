package com.jungur1.todobriefing.updater

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class ApkUpdateTest {
    private val tag = "v2.0.0"
    private val name = "todo-briefing-$tag.apk"
    private val url = "https://github.com/Jungur1/myui-nowbar-briefing/releases/download/$tag/$name"
    private val digest = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val asset = UpdateAsset(url, 3, digest)

    @Test fun onlyOfficialBoundedAssetsWithHash() {
        val item = JSONObject().put("name", name).put("browser_download_url", url).put("size", 3).put("digest", digest)
        val json = JSONObject().append("assets", item)
        assertEquals(asset, findUpdateAsset(json, tag))
        assertNull(findUpdateAsset(json, "v2.0.1"))
        item.put("browser_download_url", url.replace("github.com", "example.com"))
        assertNull(findUpdateAsset(json, tag))
        item.put("browser_download_url", url).put("size", Long.MAX_VALUE)
        assertNull(findUpdateAsset(json, tag))
        item.put("size", 3).remove("digest")
        assertNull(findUpdateAsset(json, tag))
    }

    @Test fun rejectsCorruptTruncatedAndOversizedFiles() {
        val out = ByteArrayOutputStream()
        copyVerified("abc".byteInputStream(), out, asset) { assertEquals(100, it) }
        assertEquals("abc", out.toString())
        for (bad in listOf("abd", "ab", "abcd")) {
            assertThrows(IllegalArgumentException::class.java) {
                copyVerified(bad.byteInputStream(), ByteArrayOutputStream(), asset) {}
            }
        }
    }
}
