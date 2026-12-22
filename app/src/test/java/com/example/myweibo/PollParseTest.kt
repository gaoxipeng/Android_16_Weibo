package com.example.myweibo

import com.example.myweibo.data.WeiboJsonParser
import org.junit.Assert.*
import org.junit.Test

class PollParseTest {
    @Test
    fun bracketAssignmentLoadsPoll() {
        val data = com.example.myweibo.data.parseVotePageBootstrap(
            """<script>window['__DATA__'] = {"vote_info":{"id":"abc"}};</script>"""
        )
        assertEquals("abc", data.getJSONObject("vote_info").getString("id"))
    }

    @Test
    fun missingDataDoesNotImplyExpiredLogin() {
        val error = runCatching { com.example.myweibo.data.parseVotePageBootstrap("<html></html>") }.exceptionOrNull()
        assertEquals("投票页暂未提供数据", error?.message)
    }

    @Test fun quizAnswersAreIndependentOfTheUsersSelection() {
        val poll = com.example.myweibo.data.pollFromVoteInfo(org.json.JSONObject(
            """{"vote_type":2,"vote_list":[{"id":"a","content":"甲","is_answer":0,"selected":1},{"id":"b","content":"乙","is_answer":"1","selected":0}]}""",
        ))
        assertFalse(poll.options.first().isAnswer)
        assertTrue(poll.options.last().isAnswer)
        assertFalse(poll.options.last().selected)
    }
    @Test fun picturePollUsesVotesInsteadOfParticipantCount() {
        val poll = com.example.myweibo.data.pollFromVoteInfo(org.json.JSONObject(
            """{"part_num":350,"maximum":2,"option_list":[{"title":"新","pic":"//wx3.sinaimg.cn/small/test.jpg","part_num":"205票"},{"title":"旧","part_num":263}]}""",
        ))
        assertEquals("https://wx3.sinaimg.cn/small/test.jpg", poll.options.first().imageUrl)
        val shares = requireNotNull(com.example.myweibo.data.pollVoteShares(poll.options))
        assertEquals(205.0 / 468, shares.first(), 0.00001)
        assertEquals(1.0, shares.sum(), 0.00001)
        assertNull(com.example.myweibo.data.pollVoteShares(listOf(poll.options.last().copy(count = null, countText = null))))
        assertEquals(listOf(0.0), com.example.myweibo.data.pollVoteShares(listOf(poll.options.last().copy(count = 0))))
    }
    @Test fun parsesH5CurrentAccountStateWithoutExecutingScripts() {
        val bootstrap = com.example.myweibo.data.parseVotePageBootstrap("""<script>window.__DATA__={"sk":"test-only","vote_info":{"id":"poll_1","title":"问题","status":1,"parted":1,"part_num":"7","maximum":1,"option_list":[{"id":"a","title":"甲","selected":1,"part_num":"5"},{"id":"b","title":"乙","selected":0,"part_num":"2"}]}};</script>""")
        val poll = com.example.myweibo.data.pollFromVoteInfo(bootstrap.getJSONObject("vote_info"))
        assertEquals("poll_1", poll.id)
        assertTrue(poll.hasVoted)
        assertFalse(poll.isEnded)
        assertEquals(7L, poll.participantCount)
        assertEquals("a", poll.options.first().id)
        assertTrue(poll.options.first().selected)
        assertEquals(listOf(5L, 2L), poll.options.map { it.count })
    }
    @Test(expected = IllegalStateException::class)
    fun loginPageCannotBeUsedForSubmittingVotes() {
        com.example.myweibo.data.parseVotePageBootstrap("<html>请登录</html>")
    }
    @Test fun preservesFormattedServerVoteTotals() {
        val poll = com.example.myweibo.data.pollFromVoteInfo(org.json.JSONObject(
            """{"id":"poll","parted":1,"option_list":[{"id":"a","title":"甲","selected":1,"part_num":"1.2万"},{"id":"b","title":"乙","part_num":"0"}]}""",
        ))
        assertEquals("1.2万", poll.options.first().countText)
        assertNull(poll.options.first().count)
        assertEquals(0L, poll.options.last().count)
    }
    @Test fun parsesObservedHudongVoteCard() {
        val item = WeiboJsonParser.parseTimeline("""{"statuses":[{"idstr":"5359092282688362","text_raw":"古文问答","page_info":{"object_type":"hudongvote","page_title":"出自下列哪篇作品","card_info":{"card_type":122,"vote_object":{"content":"出自下列哪篇作品","part_info":1,"expire_date":1793679777,"target_url":"https://vote.weibo.com/h5/index/index?vote_id=2026_10583312_-_8a3bb2","vote_list":[{"content":"《滕王阁序》","selected":1,"part_num":"1"},{"content":"《醉翁亭记》","selected":0,"part_num":"0"},{"content":"《赤壁赋》","part_num":"0"},{"content":"《岳阳楼记》","part_num":"0"}]}}}}]}""").items.single()
        val poll = requireNotNull(item.poll)
        assertEquals(4, poll.options.size)
        assertEquals("《滕王阁序》", poll.options.first().text)
        assertTrue(poll.options.first().selected)
        assertEquals(1L, poll.options.first().count)
        assertEquals(0L, poll.options.last().count)
        assertEquals(1L, poll.participantCount)
        assertEquals("1793679777", poll.endTime)
    }
    @Test fun parsesExplicitPollWithoutInventingHiddenCounts() {
        val item = WeiboJsonParser.parseTimeline("""{"statuses":[{"idstr":"123","text_raw":"投票","vote_info":{"title":"选一个","total":1,"options":[{"text":"甲","count":0},{"text":"乙"}],"end_time":"1800000000"}}]}""").items.single()
        assertEquals("选一个", item.poll?.title)
        assertEquals(0L, item.poll?.options?.first()?.count)
        assertNull(item.poll?.options?.last()?.count)
        assertEquals(1L, item.poll?.participantCount)
    }
    @Test fun recognizesVotePageAndNestedRetweet() {
        val item = WeiboJsonParser.parseTimeline("""{"statuses":[{"idstr":"123","text_raw":"转发","retweeted_status":{"idstr":"456","text_raw":"问题","page_info":{"object_type":"vote","page_title":"测试投票","page_url":"https://vote.weibo.com/poll/123"}}}]}""").items.single()
        assertNull(item.poll)
        assertEquals("测试投票", item.retweetedStatus?.poll?.title)
        assertTrue(item.retweetedStatus?.poll?.options?.isEmpty() == true)
    }
    @Test fun ordinaryPostMentioningPollIsNotAPoll() {
        assertNull(WeiboJsonParser.parseTimeline("""{"statuses":[{"idstr":"123","text_raw":"谈谈投票"}]}""").items.single().poll)
    }
}
