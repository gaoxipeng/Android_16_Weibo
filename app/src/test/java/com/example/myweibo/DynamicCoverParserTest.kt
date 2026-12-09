package com.example.myweibo

import com.example.myweibo.data.WeiboJsonParser
import com.example.myweibo.data.DynamicCoverImage
import com.example.myweibo.data.ImageUrlResolver
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DynamicCoverParserTest {
    // Shape of the sports dynamic returned for Ru7fT459S. The nested image
    // and stream are animation layers, not the composed cover.
    private fun status() = JSONObject("""{
        "idstr":"5371777330973144","text_raw":"http://t.cn/AXHbUkQe",
        "page_info":{"type":"23","object_type":"webpage","page_id":"232912_dynamic",
            "page_pic":"https://wx4.sinaimg.cn/large/cover.jpg",
            "card_info":{"card_type":"107","pic_url":"https://wx2.sinaimg.cn/large/overlay.jpg",
                "page_info":{"pic_info":{"pic_big":{"url":"https://d.sinaimg.cn/background.png","width":"854","height":"480"}},
                    "media_info":{"stream_url":"https://d.sinaimg.cn/background.mp4"}}}},
        "url_struct":[{"short_url":"http://t.cn/AXHbUkQe","page_id":"232912_dynamic",
            "url_title":"微博体育动态","url_type":39,"long_url":"https://weibo.com/u/1883881851"}]
    }""")

    @Test fun usesComposedCoverAndPreservesItsLink() {
        val item = requireNotNull(WeiboJsonParser.parseStatusDetail(status().toString()))
        assertEquals("https://wx4.sinaimg.cn/large/cover.jpg", item.images.single().largeUrl)
        assertEquals(854, item.images.single().width)
        assertEquals("http://t.cn/AXHbUkQe", item.text)
        assertEquals("微博体育动态", item.urlEntities.single().title)
        assertTrue(item.medias.isEmpty())
    }

    @Test fun absentCoverKeepsLinkInsteadOfShowingIncompleteOverlay() {
        val raw = status().apply {
            getJSONObject("page_info").apply {
                remove("page_pic")
                getJSONObject("card_info").remove("page_info")
            }
        }
        val item = requireNotNull(WeiboJsonParser.parseStatusDetail(raw.toString()))
        assertTrue(item.images.isEmpty())
        assertEquals("微博体育动态", item.urlEntities.single().title)
    }

    @Test fun birthdayComposesBothLayersAndPreservesItsLink() {
        val raw = status().apply {
            getJSONObject("page_info").remove("page_pic")
            getJSONArray("url_struct").getJSONObject(0).put("url_title", "今天是我的生日，来祝福我吧~")
        }
        val item = requireNotNull(WeiboJsonParser.parseStatusDetail(raw.toString()))
        val image = item.images.single()
        assertEquals("https://d.sinaimg.cn/background.png" to "https://wx2.sinaimg.cn/large/overlay.jpg",
            DynamicCoverImage.layers(image.largeUrl))
        assertEquals(image.largeUrl, ImageUrlResolver.fullscreenCandidates(image).single())
        assertEquals("http://t.cn/AXHbUkQe", item.text)
        assertEquals("今天是我的生日，来祝福我吧~", item.urlEntities.single().title)
        assertTrue(item.medias.isEmpty())
    }

    @Test fun ordinaryWebCardsAreNotConvertedToPhotos() {
        val raw = status().apply { getJSONObject("page_info").remove("card_info") }
        val item = requireNotNull(WeiboJsonParser.parseStatusDetail(raw.toString()))
        assertTrue(item.images.isEmpty())
        assertEquals(1, item.urlEntities.size)
    }
}
