package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase.Result
import com.antonchuraev.homesearchchecklist.shared.FakeAnalyticsPort
import com.antonchuraev.homesearchchecklist.shared.RecordingLogger
import com.antonchuraev.homesearchchecklist.shared.web.PortAnalyticsTracker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The web side of the gallery funnel: `opened = checklist_created(source=gallery) + failed`. */
class GalleryArrivalTest {

    private val port = FakeAnalyticsPort()
    private val logger = RecordingLogger()
    private val pending = PendingGalleryDeepLink()
    private val created = mutableListOf<String>()

    private suspend fun arrive(
        slug: String = "trip",
        utmJson: String = "{}",
        ceilingReached: Boolean = false,
        result: Result = Result.Created(42L),
    ): JsonObject = openGalleryArrival(
        slug = slug,
        utmJson = utmJson,
        pending = pending,
        analytics = PortAnalyticsTracker(port, logger),
        logger = logger,
        isCeilingReached = { ceilingReached },
        freeLimit = { 7 },
        create = {
            created += it
            result
        },
    )

    private fun names() = port.events.map { it.first }

    private fun params(index: Int): Map<String, String> =
        Json.parseToJsonElement(port.events[index].second).jsonObject.mapValues { it.value.jsonPrimitive.content }

    @Test
    fun anArrivalWithUtmReportsOpenedAndACreatedGalleryList() = runTest {
        val answer = arrive(utmJson = """{"utm_source":" gallery ","utm_term":"123","ref":"x","utm_medium":" "}""")

        assertEquals("""{"ok":true,"value":42}""", answer.toString())
        assertEquals(listOf("gallery_deeplink_opened", "checklist_created"), names())
        assertEquals(
            mapOf("template_slug" to "trip", "utm_source" to "gallery", "utm_term" to "123"),
            params(0),
        )
        assertEquals(
            mapOf(
                "template_slug" to "trip",
                "utm_source" to "gallery",
                "utm_term" to "123",
                "source" to "gallery",
                "checklist_id" to "42",
            ),
            params(1),
        )
        assertNull(pending.pending.value)
    }

    @Test
    fun anUnknownSlugReportsOpenedAndFailed() = runTest {
        val answer = arrive(slug = "gone", result = Result.NotFound)

        assertEquals("""{"ok":false,"reason":"template_not_found"}""", answer.toString())
        assertEquals(listOf("gallery_deeplink_opened", "gallery_deeplink_failed"), names())
        assertEquals(mapOf("template_slug" to "gone", "reason" to "not_found"), params(1))
    }

    @Test
    fun theFreeCeilingReportsFailedAndCreatesNothing() = runTest {
        val answer = arrive(ceilingReached = true)

        assertEquals("""{"ok":false,"reason":"free_checklist_limit","limit":7}""", answer.toString())
        assertEquals(listOf("gallery_deeplink_opened", "gallery_deeplink_failed"), names())
        assertEquals(
            mapOf("template_slug" to "trip", "reason" to "error", "error_message" to "free_checklist_limit"),
            params(1),
        )
        assertEquals(emptyList(), created)
    }

    @Test
    fun aFailedFetchReportsFailedWithItsCause() = runTest {
        val answer = arrive(result = Result.Error(IllegalStateException("offline")))

        assertEquals("""{"ok":false,"reason":"error","error":{"kind":"unknown","detail":"offline"}}""", answer.toString())
        assertEquals(listOf("gallery_deeplink_opened", "gallery_deeplink_failed"), names())
        assertEquals("offline", params(1)["error_message"])
    }

    @Test
    fun aSecondArrivalOfTheSameLinkIsCountedAgain() = runTest {
        arrive()
        arrive()

        assertEquals(
            listOf("gallery_deeplink_opened", "checklist_created", "gallery_deeplink_opened", "checklist_created"),
            names(),
        )
    }
}
