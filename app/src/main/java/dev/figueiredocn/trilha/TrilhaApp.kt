package dev.figueiredocn.trilha

import android.app.Application
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.net.Net
import dev.figueiredocn.trilha.net.OkHttpDownloader
import dev.figueiredocn.trilha.potoken.PoTokenProviderImpl
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class TrilhaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NewPipe.init(OkHttpDownloader(Net.client), Localization("pt", "BR"), ContentCountry("BR"))
        PoTokenProviderImpl.init(this)
        YoutubeStreamExtractor.setPoTokenProvider(PoTokenProviderImpl)
        Store.get(this)
    }
}
