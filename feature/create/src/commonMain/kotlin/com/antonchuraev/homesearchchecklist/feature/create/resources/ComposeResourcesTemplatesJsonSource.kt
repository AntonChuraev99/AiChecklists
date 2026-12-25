package com.antonchuraev.homesearchchecklist.feature.create.resources

import aichecklists.feature.create.generated.resources.Res
import com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesJsonSource
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * [TemplatesJsonSource] over the Compose Resource `files/templates.json` bundled in this module.
 * The resource stays here (this module opts into Android resources); the Compose-free
 * `:feature:create:data` only sees the bytes.
 */
object ComposeResourcesTemplatesJsonSource : TemplatesJsonSource {
    @OptIn(ExperimentalResourceApi::class)
    override suspend fun readTemplatesJson(): ByteArray = Res.readBytes("files/templates.json")
}
