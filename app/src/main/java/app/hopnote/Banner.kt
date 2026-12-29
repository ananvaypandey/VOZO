package app.hopnote

import android.net.*
import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.*
import com.google.android.gms.ads.*
import com.google.android.ump.*
import kotlinx.coroutines.*

// Observe connectivity solely for advertising. The mesh is independent of this state.
@Composable fun rememberOnline():Boolean {
    val ctx=LocalContext.current
    val manager=remember { ctx.getSystemService(ConnectivityManager::class.java) }
    var connected by remember { mutableStateOf(false) }
    DisposableEffect(manager) {
        val listener=object:ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network:Network,caps:NetworkCapabilities) {
                connected=caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
            override fun onLost(network:Network) { connected=false }
        }
        manager.registerDefaultNetworkCallback(listener)
        onDispose { manager.unregisterNetworkCallback(listener) }
    }
    return connected
}

class BannerConsent {
    var ready by mutableStateOf(false)
    var privacy by mutableStateOf(false)
    private var requested=false
    fun update(ctx:MainActivity) {
        if(requested) return
        requested=true
        val consent=UserMessagingPlatform.getConsentInformation(ctx)
        fun finish() {
            privacy=consent.privacyOptionsRequirementStatus==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            ready=consent.canRequestAds()
        }
        consent.requestConsentInfoUpdate(ctx,ConsentRequestParameters.Builder().build(),{
            if(!ctx.isFinishing && !ctx.isDestroyed && Store.get(ctx).call.value==null) {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(ctx) { finish() }
            } else requested=false
        },{ finish(); requested=false })
    }
    fun options(ctx:MainActivity) {
        ready=false
        UserMessagingPlatform.showPrivacyOptionsForm(ctx) { error ->
            if(error!=null) Store.get(ctx).feedback.value="Privacy options unavailable. Check your connection."
            ready=UserMessagingPlatform.getConsentInformation(ctx).canRequestAds()
        }
    }
}

@Composable fun ChatBanner(consent:BannerConsent) {
    if(!rememberOnline()) return
    val ctx=LocalContext.current as MainActivity
    LaunchedEffect(ctx) { consent.update(ctx) }
    if(!consent.ready) return
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(ctx) {
        withContext(Dispatchers.IO) { MobileAds.initialize(ctx.applicationContext) { initialized=true } }
    }
    if(!initialized) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width=maxWidth.value.toInt()
        if(width<320) return@BoxWithConstraints
        val banner=remember(width) {
            AdView(ctx).apply {
                adUnitId=BuildConfig.BANNER_ID
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx,width))
                visibility=View.GONE
                adListener=object:AdListener() {
                    override fun onAdLoaded() { visibility=View.VISIBLE }
                    override fun onAdFailedToLoad(error:LoadAdError) { visibility=View.GONE }
                }
            }
        }
        key(width) {
            AndroidView(factory={banner},modifier=Modifier.fillMaxWidth().wrapContentHeight())
            DisposableEffect(banner) {
                val observer=LifecycleEventObserver { _,event ->
                    when(event) {
                        Lifecycle.Event.ON_PAUSE -> banner.pause()
                        Lifecycle.Event.ON_RESUME -> banner.resume()
                        else -> Unit
                    }
                }
                ctx.lifecycle.addObserver(observer)
                banner.loadAd(AdRequest.Builder().build())
                onDispose {
                    ctx.lifecycle.removeObserver(observer)
                    banner.destroy()
                }
            }
        }
    }
}
