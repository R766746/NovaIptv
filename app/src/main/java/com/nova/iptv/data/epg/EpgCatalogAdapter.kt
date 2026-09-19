package com.nova.iptv.data.epg

import com.nova.iptv.domain.contract.EpgCatalog

/**
 * Adapter interface linking the legacy EpgRepository in :app to the pure EpgCatalog in :core-domain.
 */
interface EpgCatalogAdapter {
    fun toCoreDomainSource(source: com.nova.iptv.domain.model.EpgSource): com.nova.iptv.domain.model.EpgSource =
        source.toCoreDomain()

    fun toCoreDomainProgram(program: com.nova.iptv.domain.model.Program): com.nova.iptv.domain.model.Program =
        program.toCoreDomain()
}
