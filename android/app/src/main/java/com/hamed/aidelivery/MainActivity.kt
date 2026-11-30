package com.hamed.aidelivery

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textRotate
import org.maplibre.android.style.layers.PropertyFactory.textRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.sources.GeoJsonSource
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private var Night by mutableStateOf(Color(0xFF06102B))
private var Deep by mutableStateOf(Color(0xFF0B1B45))
private var Blue by mutableStateOf(Color(0xFF087BFF))
private var Cyan by mutableStateOf(Color(0xFF18E6FF))
private var White by mutableStateOf(Color(0xFFF5FAFF))
private var Soft by mutableStateOf(Color(0xFF9BB7D8))
private var Lime by mutableStateOf(Color(0xFF63F5C8))

private object SharedIntentState { var url by mutableStateOf<String?>(null) }

class MainActivity : ComponentActivity() {
    private fun captureSharedIntent(incoming:Intent?) {
        if(incoming==null) return
        val raw=when(incoming.action) {
            Intent.ACTION_SEND -> incoming.getStringExtra(Intent.EXTRA_TEXT) ?: incoming.clipData?.getItemAt(0)?.coerceToText(this)?.toString()
            Intent.ACTION_VIEW -> incoming.dataString
            else -> null
        } ?: incoming.clipData?.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        val link=Regex("(?:https?://|geo:)[^\\s]+",RegexOption.IGNORE_CASE).find(raw)?.value
            ?: raw.takeIf { it.startsWith("https://",true) || it.startsWith("http://",true) || it.startsWith("geo:",true) }
        if(!link.isNullOrBlank()) SharedIntentState.url=link.trimEnd(')',']','.',',')
    }

    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureSharedIntent(intent)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        captureSharedIntent(intent)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.statusBarColor=android.graphics.Color.TRANSPARENT
        window.navigationBarColor=android.graphics.Color.rgb(6,16,43)
        MapLibre.getInstance(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        DriverLocation.restore(this)
        setContent {
            var databaseReady by remember { mutableStateOf(false) }
            var databaseError by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                try {
                    withContext(Dispatchers.IO) { DriverDatabase.init(this@MainActivity) }
                    databaseReady=true
                } catch(e:Exception) { databaseError=e.message ?: "تعذر تثبيت قاعدة الرياض" }
            }
            if(databaseReady) HamedDriverApp()
            else Box(Modifier.fillMaxSize().background(Night),contentAlignment=Alignment.Center) {
                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(color=Cyan)
                    Text(databaseError ?: "جارٍ تجهيز قاعدة الرياض المحلية...",color=White,fontSize=14.sp)
                }
            }
        }
    }
    override fun onPause() { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); super.onPause() }
    override fun onResume() { super.onResume(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
}

private object DriverLocation {
    var current by mutableStateOf<Location?>(null)
    var tracking by mutableStateOf(false)
    var message by mutableStateOf("اضغط تحديد موقعي لبدء التتبع")

    fun restore(context:Context) {
        val prefs=context.getSharedPreferences("driver_core_location",Context.MODE_PRIVATE)
        tracking=prefs.getBoolean("tracking_active",false)
        val lat=prefs.getString("lat",null)?.toDoubleOrNull()
        val lon=prefs.getString("lon",null)?.toDoubleOrNull()
        if(lat!=null && lon!=null) current=Location("hamed-service").apply {
            latitude=lat;longitude=lon;accuracy=prefs.getFloat("accuracy",50f)
            time=prefs.getLong("time",System.currentTimeMillis()); if(prefs.getBoolean("has_bearing",false)) bearing=prefs.getFloat("bearing",0f); speed=prefs.getFloat("speed",0f)
        }
        val wasTracking=tracking
        tracking=false
        message=if(wasTracking) "إعادة تشغيل خدمة تتبع الموقع..." else "اضغط تحديد موقعي لبدء التتبع"
        if(wasTracking) start(context)
    }

    fun start(context:Context) {
        val fine=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val coarse=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
        if(!fine && !coarse) { message="لم يتم منح إذن الموقع"; return }
        try {
            ContextCompat.startForegroundService(context,Intent(context,LocationTrackingService::class.java))
            tracking=true;message="التتبع المباشر يعمل مع إشعار دائم"
        } catch(e:Exception) { message="تعذر تشغيل خدمة الموقع: ${e.message}" }
    }

    fun stop(context:Context) {
        context.stopService(Intent(context,LocationTrackingService::class.java))
        tracking=false;message="تم إيقاف تتبع الموقع"
    }
}

@Composable
private fun HamedDriverApp() {
    val context= LocalContext.current
    val scope= rememberCoroutineScope()
    val prefs= remember { context.getSharedPreferences("driver_core",Context.MODE_PRIVATE) }
    var themeMode by remember { mutableStateOf(prefs.getString("theme_mode","auto") ?: "auto") }
    var isDarkTheme by remember { mutableStateOf(true) }
    var mapStyleDarkMode by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(themeMode) {
        while(true) {
            isDarkTheme=resolveDarkTheme(themeMode,java.time.LocalTime.now().hour)
            if(themeMode!="auto") break
            kotlinx.coroutines.delay(60_000L)
        }
    }
    LaunchedEffect(isDarkTheme) {
        if(isDarkTheme) {
            Night=Color(0xFF06102B);Deep=Color(0xFF0B1B45);Blue=Color(0xFF087BFF)
            Cyan=Color(0xFF18E6FF);White=Color(0xFFF5FAFF);Soft=Color(0xFF9BB7D8);Lime=Color(0xFF63F5C8)
        } else {
            Night=Color(0xFFF1F5FA);Deep=Color(0xFFFFFFFF);Blue=Color(0xFF075FC4)
            Cyan=Color(0xFF007F91);White=Color(0xFF17263A);Soft=Color(0xFF53657A);Lime=Color(0xFF16845F)
        }
    }
    SideEffect {
        (context as? ComponentActivity)?.window?.let { window ->
            window.navigationBarColor=if(isDarkTheme) android.graphics.Color.rgb(6,16,43) else android.graphics.Color.rgb(241,245,250)
            val bars=WindowCompat.getInsetsController(window,window.decorView)
            bars.isAppearanceLightStatusBars=!isDarkTheme
            bars.isAppearanceLightNavigationBars=!isDarkTheme
        }
    }
    var arabic by remember { mutableStateOf(prefs.getBoolean("arabic",true)) }
    var voiceEnabled by remember { mutableStateOf(prefs.getBoolean("voice_enabled",true)) }
    var places by remember { mutableStateOf(emptyList<FoodPlace>()) }
    var neighborhoods by remember { mutableStateOf(emptyList<RiyadhNeighborhood>()) }
    val dbStats=remember { DriverDatabase.stats() }
    var workActive by remember { mutableStateOf(prefs.getBoolean("work_active",false)) }
    var orderActive by remember { mutableStateOf(prefs.getBoolean("order_active",false)) }
    var externalNavigationActive by remember { mutableStateOf(false) }
    var pendingExternalDestination by remember { mutableStateOf<RestaurantCluster?>(null) }
    var clusters by remember { mutableStateOf(emptyList<RestaurantCluster>()) }
    var target by remember { mutableStateOf<RestaurantCluster?>(null) }
    var route by remember { mutableStateOf<RoutePlan?>(null) }
    var routeIndex by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("قاعدة الرياض المعتمدة: ${dbStats.totalRecords} سجل") }
    var error by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var autoMode by remember { mutableStateOf(prefs.getBoolean("auto_mode",true)) }
    var followMe by remember { mutableStateOf(true) }
    var showPlaces by remember { mutableStateOf(false) }
    var excludedUntil by remember {
        mutableStateOf(runCatching {
            val saved=JSONObject(prefs.getString("excluded_until","{}") ?: "{}")
            buildMap { val keys=saved.keys(); while(keys.hasNext()){ val k=keys.next(); put(k,saved.optLong(k)) } }
        }.getOrDefault(emptyMap()))
    }
    val excluded=excludedUntil.filterValues { it>System.currentTimeMillis() }.keys
    var lastAutoSwitch by remember { mutableLongStateOf(0L) }
    var targetArrivalAt by remember { mutableLongStateOf(0L) }
    var dwellSecondsLeft by remember { mutableIntStateOf(300) }
    var lastRouteAttempt by remember { mutableLongStateOf(0L) }
    var lastRerouteAt by remember { mutableLongStateOf(0L) }
    var offRouteCount by remember { mutableIntStateOf(0) }
    var routeRequestToken by remember { mutableIntStateOf(0) }
    var spokenInstructionIndex by remember { mutableIntStateOf(-1) }
    var speechEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var speechReady by remember { mutableStateOf(false) }
    var offlineBusy by remember { mutableStateOf(false) }
    var offlineProgress by remember { mutableIntStateOf(0) }
    var offlineStatus by remember { mutableStateOf("") }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var routeProgress by remember { mutableStateOf<RouteProgress?>(null) }
    var routeProgressMeters by remember { mutableFloatStateOf(0f) }
    var routeGeneration by remember { mutableIntStateOf(0) }
    val gpsFix=DriverLocation.current
    val motionAnimator=remember { ContinuousNavigationMotion() }
    val routeMotionPath=remember(route) { route?.let { RouteMotionPath(it.coordinates) } }
    val latestGpsFix by rememberUpdatedState(gpsFix)
    val latestRoute by rememberUpdatedState(route)
    val latestRouteMotionPath by rememberUpdatedState(routeMotionPath)
    val latestMap by rememberUpdatedState(map)
    val latestFollowMe by rememberUpdatedState(followMe)
    val latestNavigationActive by rememberUpdatedState(workActive || orderActive || externalNavigationActive)
    var routeGeometryFrame by remember { mutableIntStateOf(0) }
    var routeUiDistance by remember(routeGeneration) { mutableFloatStateOf(0f) }
    val animatedRouteDistance=routeUiDistance
    val predictedDisplayDistance=routeUiDistance.toDouble()

    // One frame-clock owns camera + marker motion. Per-frame coordinates are deliberately
    // kept out of Compose state so the entire screen is not recomposed 60 times per second.
    LaunchedEffect(routeGeneration,DriverLocation.tracking) {
        var lastMarkerFrame=0L
        var lastGeometryFrame=0L
        var lastUiFrame=0L
        var lastCameraFixTime=Long.MIN_VALUE
        while(true) {
            withFrameNanos { frameNanos ->
                val nowElapsed=SystemClock.elapsedRealtime()
                val nowWall=System.currentTimeMillis()
                val activeRoute=latestRoute
                val fix=latestGpsFix
                val activeMap=latestMap
                if(activeRoute!=null) {
                    val path=latestRouteMotionPath
                    if(path!=null) {
                        val motion=motionAnimator.frame(nowElapsed)
                        val distance=motion.distanceAlongMeters.coerceIn(0.0,path.lengthMeters)
                        val point=path.progressAtDistance(distance).point
                        val speed=(fix?.speed ?: 0f).coerceIn(0f,45f)
                        val heading=path.adaptiveBearing(distance,speed,motion.heading)
                        // Let MapLibre's native camera animator interpolate between accepted
                        // GPS targets. Calling moveCamera on every frame bypassed its
                        // easing and caused visible micro-stutters, especially while turning.
                        if(activeMap!=null && latestFollowMe && fix!=null && fix.time!=lastCameraFixTime) {
                            val current=activeMap.cameraPosition
                            activeMap.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder(current)
                                    .target(LatLng(point.first,point.second))
                                    .zoom(if(latestNavigationActive) maxOf(current.zoom,17.4) else current.zoom)
                                    .tilt(if(latestNavigationActive) 52.0 else current.tilt)
                                    .bearing((((heading%360f)+360f)%360f).toDouble())
                                    .build()
                            ),780)
                            lastCameraFixTime=fix.time
                        }
                        if(activeMap!=null && frameNanos-lastMarkerFrame>=20_000_000L) {
                            updateUserSourceFrame(activeMap,point.first,point.second,heading)
                            lastMarkerFrame=frameNanos
                        }
                        if(frameNanos-lastGeometryFrame>=200_000_000L) {
                            routeUiDistance=distance.toFloat()
                            routeGeometryFrame++
                            lastGeometryFrame=frameNanos
                        }
                        if(frameNanos-lastUiFrame>=200_000_000L) {
                            routeProgressMeters=distance.toFloat()
                            lastUiFrame=frameNanos
                        }
                    }
                } else if(fix!=null) {
                    // Outside a route, bridge the GPS reporting interval with a bounded
                    // short prediction rather than holding the camera at stale coordinates.
                    val age=((nowWall-fix.time).coerceIn(0L,900L))/1000.0
                    val speed=fix.speed.coerceIn(0f,45f)
                    val point=projectGpsCoordinate(fix.latitude,fix.longitude,fix.bearing,speed*age)
                    val heading=fix.bearing
                    if(activeMap!=null && latestFollowMe && fix.time!=lastCameraFixTime) {
                        val current=activeMap.cameraPosition
                        activeMap.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder(current)
                                .target(LatLng(point.first,point.second))
                                .zoom(if(latestNavigationActive) maxOf(current.zoom,17.4) else current.zoom)
                                .tilt(if(latestNavigationActive) 52.0 else current.tilt)
                                .bearing((((heading%360f)+360f)%360f).toDouble())
                                .build()
                        ),780)
                        lastCameraFixTime=fix.time
                    }
                    if(activeMap!=null && frameNanos-lastMarkerFrame>=20_000_000L) {
                        updateUserSourceFrame(activeMap,point.first,point.second,heading)
                        lastMarkerFrame=frameNanos
                    }
                }
            }
        }
    }



    DisposableEffect(context) {
        val receiver=object:BroadcastReceiver() {
            override fun onReceive(ctx:Context?,intent:Intent?) {
                if(intent?.action!=LocationTrackingService.ACTION_LOCATION) return
                val lat=intent.getDoubleExtra("lat",Double.NaN)
                val lon=intent.getDoubleExtra("lon",Double.NaN)
                if(lat.isFinite() && lon.isFinite()) {
                    DriverLocation.current=Location("hamed-service").apply {
                        latitude=lat;longitude=lon;accuracy=intent.getFloatExtra("accuracy",50f)
                        time=intent.getLongExtra("time",System.currentTimeMillis()); if(intent.getBooleanExtra("has_bearing",false)) bearing=intent.getFloatExtra("bearing",0f); speed=intent.getFloatExtra("speed",0f)
                    }
                    DriverLocation.tracking=true
                    DriverLocation.message="دقة الموقع ±${DriverLocation.current?.accuracy?.toInt() ?: 0} م · تتبع بالخلفية"
                }
            }
        }
        ContextCompat.registerReceiver(context,receiver,IntentFilter(LocationTrackingService.ACTION_LOCATION),ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    DisposableEffect(context) {
        lateinit var engine:TextToSpeech
        engine=TextToSpeech(context) { result ->
            if(result==TextToSpeech.SUCCESS) {
                val preferred=if(arabic) Locale("ar","SA") else Locale.US
                val fallback=if(arabic) Locale("ar") else Locale.UK
                val chosen=if(engine.isLanguageAvailable(preferred)>=TextToSpeech.LANG_AVAILABLE) preferred else fallback
                speechReady=engine.isLanguageAvailable(chosen)>=TextToSpeech.LANG_AVAILABLE
                if(speechReady) { engine.language=chosen;engine.setSpeechRate(1.0f);engine.setPitch(1.0f) }
            } else speechReady=false
        }
        speechEngine=engine
        onDispose { speechReady=false;engine.stop();engine.shutdown();speechEngine=null }
    }
    LaunchedEffect(speechEngine,arabic) {
        speechEngine?.let { engine ->
            val preferred=if(arabic) Locale("ar","SA") else Locale.US
            val fallback=if(arabic) Locale("ar") else Locale.UK
            val chosen=if(engine.isLanguageAvailable(preferred)>=TextToSpeech.LANG_AVAILABLE) preferred else fallback
            speechReady=engine.isLanguageAvailable(chosen)>=TextToSpeech.LANG_AVAILABLE
            if(speechReady) engine.language=chosen
        }
    }

    var lastClusterRefreshAt by remember { mutableLongStateOf(0L) }
    var lastClusterRefreshLat by remember { mutableStateOf(Double.NaN) }
    var lastClusterRefreshLon by remember { mutableStateOf(Double.NaN) }
    fun recalculate(additionalExcluded:Set<String> = emptySet(),force:Boolean=false) {
        val loc=DriverLocation.current ?: return
        val now=System.currentTimeMillis()
        val moved=if(lastClusterRefreshLat.isFinite() && lastClusterRefreshLon.isFinite())
            ClusterEngine.distance(lastClusterRefreshLat,lastClusterRefreshLon,loc.latitude,loc.longitude) else Double.MAX_VALUE
        if(!force && lastClusterRefreshAt>0L && moved<100.0 && now-lastClusterRefreshAt<30_000L) return
        lastClusterRefreshAt=now;lastClusterRefreshLat=loc.latitude;lastClusterRefreshLon=loc.longitude
        clusters=DriverDatabase.restaurantClusters(loc.latitude,loc.longitude,excluded+additionalExcluded)
        if(workActive && !orderActive && autoMode) {
            val best=clusters.firstOrNull()
            val old=target
            if(best!=null && (old==null || old.id !in clusters.map { it.id })) {
                if(old?.id!=best.id) { target=best; route=null; targetArrivalAt=0L; dwellSecondsLeft=300; lastAutoSwitch=now; status="تم اختيار أفضل تجمع قريب؛ جارٍ توجيهك" }
            }
        }
    }
    fun requestRoute(destination:RestaurantCluster,force:Boolean=false) {
        val loc=DriverLocation.current ?: run { error="حدد موقعك أولاً"; return }
        val now=System.currentTimeMillis()
        if(busy || (!force && now-lastRouteAttempt<5000L)) return
        lastRouteAttempt=now
        routeRequestToken += 1
        val requestToken=routeRequestToken
        val forwardBearing=route?.let { routeBearingAtDistance(it.coordinates,routeProgressMeters.toDouble(),loc.bearing) }
        val gpsBearing=loc.bearing.takeIf { loc.hasBearing() && loc.hasSpeed() && loc.speed>1.5f }
        val bearingAligned=gpsBearing!=null && forwardBearing!=null && abs(((gpsBearing-forwardBearing+540f)%360f)-180f)<90f
        val initialBearing=if(bearingAligned) gpsBearing else forwardBearing ?: gpsBearing
        routeGeneration+=1;routeProgress=null;routeProgressMeters=0f;routeUiDistance=0f;routeIndex=0
        motionAnimator.reset(0.0,loc.speed,loc.bearing,SystemClock.elapsedRealtime())
        val destinationChanged=target?.id!=destination.id
        target=destination
        if(destinationChanged) { targetArrivalAt=0L;dwellSecondsLeft=300 }
        busy=true; error=null; route=null; spokenInstructionIndex=-1
        scope.launch {
            try {
                val calculated=RiyadhRouter.route(loc.latitude,loc.longitude,destination.latitude,destination.longitude,english=!arabic,startBearing=initialBearing)
                if(requestToken==routeRequestToken && target?.id==destination.id && (workActive || orderActive || externalNavigationActive)) {
                    val currentFix=DriverLocation.current ?: loc
                    val initialMatch=matchForwardRouteProgress(calculated.coordinates,currentFix.latitude,currentFix.longitude)
                    val initialPath=RouteMotionPath(calculated.coordinates)
                    val initialHeading=initialPath.adaptiveBearing(initialMatch.distanceAlongMeters,currentFix.speed,currentFix.bearing)
                    val progressNow=System.currentTimeMillis()
                    val motionNow=SystemClock.elapsedRealtime()
                    routeProgress=initialMatch.copy(timeMillis=progressNow)
                    routeProgressMeters=initialMatch.distanceAlongMeters.toFloat()
                    routeUiDistance=initialMatch.distanceAlongMeters.toFloat()
                    motionAnimator.reset(initialMatch.distanceAlongMeters,currentFix.speed,initialHeading,motionNow)
                    route=calculated
                    routeIndex=initialMatch.segmentIndex
                    status=if(arabic) {
                        if(calculated.alternatives.isNotEmpty()) "تم العثور على مسار أمامي و${calculated.alternatives.size} مسارات بديلة" else "تم حساب المسار الأمامي"
                    } else {
                        if(calculated.alternatives.isNotEmpty()) "Forward route found with ${calculated.alternatives.size} alternatives" else "Forward route calculated"
                    }
                }
            } catch(e:Exception) {
                if(requestToken==routeRequestToken) error=e.message ?: "تعذر حساب المسار"
            } finally {
                if(requestToken==routeRequestToken) busy=false
            }
        }
    }

    fun downloadOfflineArea() {
        val loc=DriverLocation.current ?: run { error="حدد موقعك قبل حفظ الخريطة"; return }
        val connectivity=context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps=connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        if(caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)!=true) {
            error="حفظ الخرائط متاح عبر Wi‑Fi فقط لتوفير بياناتك"
            return
        }
        if(offlineBusy) return
        offlineBusy=true;offlineProgress=0;offlineStatus="جارٍ تجهيز خريطة محيطك..."
        val bounds=org.maplibre.android.geometry.LatLngBounds.Builder()
            .include(LatLng(loc.latitude+0.012,loc.longitude+0.015))
            .include(LatLng(loc.latitude-0.012,loc.longitude-0.015))
            .build()
        val definition=OfflineTilePyramidRegionDefinition(
            if(isDarkTheme) "https://tiles.openfreemap.org/styles/dark" else "https://tiles.openfreemap.org/styles/liberty",bounds,10.0,15.0,1.0f
        )
        val metadata=JSONObject().put("name","Hamed Riyadh courier area").put("createdAt",System.currentTimeMillis()).toString().toByteArray()
        try {
            OfflineManager.getInstance(context).createOfflineRegion(definition,metadata,object:OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(region:OfflineRegion) {
                    region.setObserver(object:OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(status:org.maplibre.android.offline.OfflineRegionStatus) {
                            val total=status.requiredResourceCount
                            offlineProgress=if(total>0) ((status.completedResourceCount*100)/total).toInt().coerceIn(0,100) else 0
                            offlineStatus=if(status.isComplete) {
                                offlineBusy=false
                                region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                "تم حفظ خريطة محيطك للعمل دون إنترنت"
                            } else "حفظ الخريطة: $offlineProgress%"
                        }
                        override fun onError(error:org.maplibre.android.offline.OfflineRegionError) {
                            offlineBusy=false;offlineStatus="تعذر حفظ بعض موارد الخريطة"
                        }
                        override fun mapboxTileCountLimitExceeded(limit:Long) {
                            offlineBusy=false;region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            offlineStatus="تم إيقاف التنزيل لحماية حدّ البلاطات ($limit)"
                        }
                    })
                    region.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }
                override fun onError(error:String) {
                    offlineBusy=false;offlineStatus="تعذر بدء حفظ الخريطة"
                }
            })
        } catch(e:Exception) {
            offlineBusy=false;offlineStatus="تعذر حفظ الخريطة: ${e.message}"
        }
    }

    val permission= rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if(grants[Manifest.permission.ACCESS_FINE_LOCATION]==true || grants[Manifest.permission.ACCESS_COARSE_LOCATION]==true) DriverLocation.start(context)
        else { workActive=false;prefs.edit().putBoolean("work_active",false).apply(); error="يلزم إذن الموقع لبدء العمل واكتشاف أقرب التجمعات" }
    }

    LaunchedEffect(SharedIntentState.url) {
        val link=SharedIntentState.url
        if(!link.isNullOrBlank()) {
            status=if(arabic) "استلمت رابط الوجهة؛ جارٍ تحديد موقعها" else "Destination link received; resolving location"
            val point=runCatching { SharedDestinationResolver.resolve(link) }.getOrNull()
            if(point!=null) {
                val destination=RestaurantCluster("shared-"+link.hashCode().toUInt().toString(16),point.first,point.second,emptyList(),0.0,"وجهة الطلب",0.0,if(arabic) "موقع الطلب" else "Order destination")
                pendingExternalDestination=destination;externalNavigationActive=false;target=null;route=null;followMe=false;spokenInstructionIndex=-1;status=if(arabic) "تم تحديد وجهة الرابط؛ اضغط ابدأ الملاحة للانطلاق" else "Destination resolved; press Start navigation"
            } else error=if(arabic) "تعذر استخراج موقع من الرابط. جرّب مشاركة رابط موقع مباشر." else "Could not read a map location from this link."
            SharedIntentState.url=null
        }
    }
    LaunchedEffect(error) { if(error!=null) { kotlinx.coroutines.delay(3500); error=null } }
    LaunchedEffect(offlineStatus,offlineBusy) { if(offlineStatus.isNotBlank() && !offlineBusy) { kotlinx.coroutines.delay(4500); offlineStatus="" } }

    LaunchedEffect(Unit) {
        val loaded=withContext(Dispatchers.IO) { DriverDatabase.all() to DriverDatabase.allNeighborhoods() }
        places=loaded.first
        neighborhoods=loaded.second
        if(places.isEmpty()) status="تعذر تحميل قاعدة الرياض المدمجة"
        else { status="تم تحميل قاعدة الرياض: ${dbStats.totalRecords} سجل"; recalculate(force=true) }
    }
    LaunchedEffect(target?.id,workActive,orderActive,externalNavigationActive) {
        val selected=target
        if((workActive && !orderActive || externalNavigationActive) && selected!=null && route==null && !busy && DriverLocation.current!=null) requestRoute(selected)
    }
    LaunchedEffect(workActive,orderActive,autoMode,target?.id,externalNavigationActive) {
        while(workActive && !orderActive && autoMode && !externalNavigationActive && target!=null) {
            val selected=target
            if(selected!=null) {
                val now=System.currentTimeMillis()
                // Arrival starts a one-shot clock; moving away never pauses or resets it.
                if(targetArrivalAt==0L) {
                    val loc=DriverLocation.current
                    if(loc!=null) {
                        val distance=ClusterEngine.distance(loc.latitude,loc.longitude,selected.latitude,selected.longitude)
                        if(distance<=CourierRules.arrivalRadiusMeters(selected.radiusMeters)) {
                            targetArrivalAt=now;dwellSecondsLeft=300
                            status=if(arabic) "وصلت إلى التجمع؛ بدأ عداد الخمس دقائق ولن يتوقف بالمغادرة" else "Hotspot reached; timer continues while moving"
                        }
                    }
                }
                if(targetArrivalAt>0L) {
                    dwellSecondsLeft=((CourierRules.WAIT_WITHOUT_ORDER_MS-(now-targetArrivalAt)).coerceAtLeast(0L)/1000L).toInt()
                    if(CourierRules.waitExpired(targetArrivalAt,now,orderActive)) {
                        excludedUntil=excludedUntil+(selected.id to CourierRules.exclusionUntil(now,false))
                        prefs.edit().putString("excluded_until",JSONObject(excludedUntil.mapValues { it.value.toString() }).toString()).apply()
                        target=null;route=null;targetArrivalAt=0L;dwellSecondsLeft=300
                        status=if(arabic) "انتهت خمس دقائق دون طلب؛ استُبعد التجمع 15 دقيقة ويجري اختيار التالي" else "Five minutes elapsed; hotspot excluded for 15 minutes"
                        recalculate(setOf(selected.id),force=true)
                        break
                    }
                }
            }
            kotlinx.coroutines.delay(1000)
        }
    }
    LaunchedEffect(DriverLocation.current?.latitude,DriverLocation.current?.longitude,gpsFix?.speed,route,voiceEnabled,speechReady) {
        val loc=DriverLocation.current ?: return@LaunchedEffect
        recalculate()
        route?.let { r ->
            val matched=matchForwardRouteProgress(r.coordinates,loc.latitude,loc.longitude,routeProgress)
            val progress=stabilizeForwardRouteProgress(r.coordinates,routeProgress,matched,loc.speed,loc.accuracy,loc.time)
            routeProgress=progress
            routeIndex=progress.segmentIndex
            routeProgressMeters=progress.distanceAlongMeters.toFloat()
            val motionDistance=matched.distanceAlongMeters
            val heading=routeMotionPath?.adaptiveBearing(motionDistance,loc.speed,if(loc.hasBearing()) loc.bearing else 0f)
                ?: routeBearingAtDistance(r.coordinates,motionDistance,if(loc.hasBearing()) loc.bearing else 0f)
            motionAnimator.updateFix(motionDistance,loc.speed,heading,SystemClock.elapsedRealtime())

            val next=r.instructions.firstOrNull { it.atRouteIndex>=routeIndex && it.atRouteIndex>spokenInstructionIndex }
            val distanceAhead=next?.let { routeDistanceToInstruction(r,routeProgressMeters.toDouble(),it) }
            val voiceLeadMeters=maneuverVoiceLeadMeters(gpsFix?.speed ?: 0f)
            if(next!=null && distanceAhead!=null && distanceAhead<=voiceLeadMeters) {
                if(!voiceEnabled) spokenInstructionIndex=next.atRouteIndex
                else if(speechReady) {
                    val spoken=if(arabic) comicArabic(next.text) else comicEnglish(next.text)
                    val result=speechEngine?.speak(spoken,TextToSpeech.QUEUE_FLUSH,null,"maneuver-"+next.atRouteIndex)
                    if(result==TextToSpeech.SUCCESS) spokenInstructionIndex=next.atRouteIndex
                }
            }
            val deviation=maxOf(nearestRouteDistance(r.coordinates,loc.latitude,loc.longitude),progress.deviationMeters)
            offRouteCount=if(deviation>OffRouteRules.CONSECUTIVE_DEVIATION_METERS && loc.accuracy<=35f) offRouteCount+1 else 0
            val now=System.currentTimeMillis()
            if(OffRouteRules.shouldReroute(deviation,loc.accuracy.toDouble(),offRouteCount,now-lastRerouteAt) && !busy) {
                lastRerouteAt=now;offRouteCount=0;status=if(arabic) "انحراف عن المسار؛ إعادة التوجيه الآن" else "Off route — recalculating now"
                target?.let { requestRoute(it,force=true) }
            }
        }
        target?.let { active -> if((workActive && !orderActive || externalNavigationActive) && route==null && !busy && DriverLocation.tracking) requestRoute(active) }
    }
    DisposableEffect(map) {
        val activeMap=map
        val gestureListener=MapLibreMap.OnCameraMoveStartedListener { reason ->
            if(reason==MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) followMe=false
        }
        activeMap?.addOnCameraMoveStartedListener(gestureListener)
        onDispose { activeMap?.removeOnCameraMoveStartedListener(gestureListener) }
    }

    MaterialTheme(colorScheme=if(isDarkTheme) darkColorScheme(primary=Cyan,background=Night,surface=Deep,onPrimary=Night,onBackground=White,onSurface=White) else lightColorScheme(primary=Blue,background=Night,surface=Deep,onPrimary=Color.White,onBackground=White,onSurface=White)) {
        Box(Modifier.fillMaxSize().background(Night)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                HeaderBar(status,dbStats,arabic)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val mapView= remember { MapView(context).apply { onCreate(Bundle()) } }
                    AndroidView(factory={ mapView },modifier=Modifier.fillMaxSize(),update={})
                    DisposableMapLifecycle(mapView)
                    LaunchedEffect(mapView) {
                        mapView.getMapAsync { m ->
                            map=m
                            mapView.post { if(mapView.height>0) m.setPadding(0,(mapView.height*0.24f).toInt(),0,0) }
                            m.setStyle(Style.Builder().fromUri(if(isDarkTheme) "https://tiles.openfreemap.org/styles/dark" else "https://tiles.openfreemap.org/styles/liberty")) { style ->
                                mapStyleDarkMode=isDarkTheme
                                addMapLayers(style)
                                val loc=DriverLocation.current
                                if(loc!=null) m.moveCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude,loc.longitude),13.2))
                                else m.moveCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(LatLng(24.7136,46.6753),11.5))
                                updateClusterSource(m,clusters,DriverLocation.current,3000.0)
                                updateUserSource(m,DriverLocation.current,DriverLocation.current?.bearing ?: 0f)
                                updateDestinationSource(m,target)
                                route?.let { updateRouteSources(m,it,predictedDisplayDistance,target,routeMotionPath) }
                            }
                        }
                    }
                    LaunchedEffect(isDarkTheme,map) {
                        val m=map
                        if(m!=null && mapStyleDarkMode!=null && mapStyleDarkMode!=isDarkTheme) {
                            val styleUri=if(isDarkTheme) "https://tiles.openfreemap.org/styles/dark" else "https://tiles.openfreemap.org/styles/liberty"
                            m.setStyle(Style.Builder().fromUri(styleUri)) { style ->
                                mapStyleDarkMode=isDarkTheme
                                addMapLayers(style)
                                updateClusterSource(m,if(orderActive || !workActive) emptyList() else clusters,DriverLocation.current,3000.0)
                                updateUserSource(m,DriverLocation.current,DriverLocation.current?.bearing ?: 0f)
                                updateDestinationSource(m,target)
                                route?.let { updateRouteSources(m,it,predictedDisplayDistance,target,routeMotionPath) }
                            }
                        }
                    }
                    LaunchedEffect(clusters,map,DriverLocation.current,orderActive,workActive) { map?.let { updateClusterSource(it,if(orderActive || !workActive) emptyList() else clusters,DriverLocation.current,3000.0) } }
                    LaunchedEffect(target,map) { map?.let { updateDestinationSource(it,target) } }
                    LaunchedEffect(route,map,routeGeometryFrame,orderActive,workActive,externalNavigationActive) { map?.let { m -> if(route!=null && (workActive || orderActive || externalNavigationActive)) updateRouteSources(m,route!!,predictedDisplayDistance,target,routeMotionPath,includeStatic=false) else clearRouteSources(m) } }
                    LaunchedEffect(route,map,target,mapStyleDarkMode,routeIndex,orderActive,workActive,externalNavigationActive) { map?.let { m -> if(route!=null && (workActive || orderActive || externalNavigationActive)) updateRouteSources(m,route!!,predictedDisplayDistance,target,routeMotionPath,includeProgress=false) } }

                    Column(Modifier.align(Alignment.TopEnd).padding(12.dp),verticalArrangement=Arrangement.spacedBy(9.dp),horizontalAlignment=Alignment.End) {
                        if(workActive && !orderActive) GlowButton("⇄",if(arabic) "تبديل التجمع" else "Switch hotspot") {
                            routeRequestToken+=1;busy=false
                            val current=target
                            if(current!=null) {
                                excludedUntil=excludedUntil+(current.id to (System.currentTimeMillis()+CourierRules.MANUAL_EXCLUSION_MS))
                                prefs.edit().putString("excluded_until",JSONObject(excludedUntil.mapValues { e -> e.value.toString() }).toString()).apply()
                            }
                            target=null;route=null;targetArrivalAt=0L
                            status=if(arabic) "تم استبعاد التجمع السابق 10 دقائق؛ جارٍ اختيار بديل" else "Previous hotspot excluded for 10 minutes; finding another"
                            recalculate(current?.let { setOf(it.id) } ?: emptySet(),force=true)
                        }
                        GlowButton("◎",if(arabic) "موقعي" else "My location") {
                            val loc=DriverLocation.current
                            if(loc!=null) {
                                // Use the same GPS/route-follow controller as normal navigation.
                                followMe=true
                            } else if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) DriverLocation.start(context)
                            else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                        if(!orderActive) GlowButton("⌖",if(arabic) "التجمعات" else "Hotspots") { showPlaces=true }
                        GlowButton("↓",if(arabic) "حفظ المنطقة" else "Save area") { downloadOfflineArea() }
                    }
                    if(route!=null && !followMe) Column(Modifier.align(Alignment.BottomEnd).padding(end=12.dp,bottom=172.dp)) {
                        GlowButton("◎",if(arabic) "إعادة التوسيط" else "Resume navigation") {
                            if(DriverLocation.current!=null) {
                                // Re-enable the single follow controller. Avoid a competing 1.2s
                                // animateCamera call while the live GPS/heading synchronizer runs.
                                followMe=true
                            }
                        }
                    }
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        if(offlineStatus.isNotBlank()) Surface(color=Deep.copy(alpha=.94f),shape=RoundedCornerShape(12.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Cyan.copy(alpha=.35f))) { Text(offlineStatus,color=if(offlineBusy)Cyan else Lime,fontSize=10.sp,modifier=Modifier.padding(horizontal=12.dp,vertical=8.dp)) }
                        if(pendingExternalDestination!=null) Surface(color=Deep.copy(alpha=.97f),shape=RoundedCornerShape(18.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Cyan.copy(alpha=.7f)),shadowElevation=12.dp) {
                            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                                Text(if(arabic) "وجهة مستلمة من رابط مشاركة" else "Shared destination received",color=Cyan,fontSize=11.sp,fontWeight=FontWeight.Bold)
                                Text(if(arabic) "تم تحديد الموقع. ابدأ الملاحة لعرض المسار وتتبع الحركة." else "Location resolved. Start navigation to view the route and follow your movement.",color=White,fontSize=12.sp)
                                Button(onClick={
                                    val destination=pendingExternalDestination
                                    if(destination!=null) {
                                        pendingExternalDestination=null
                                        target=destination
                                        externalNavigationActive=true
                                        followMe=true
                                        requestRoute(destination,force=true)
                                    }
                                },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Blue,contentColor=White),shape=RoundedCornerShape(13.dp)) {
                                    Text(if(arabic) "ابدأ الملاحة" else "Start navigation")
                                }
                            }
                        }
                        else if(route!=null && target!=null && (workActive || orderActive || externalNavigationActive)) RouteCard(route!!,routeIndex,animatedRouteDistance.toDouble(),target!!,arabic,targetArrivalAt>0L,dwellSecondsLeft)
                        else if(orderActive) Surface(color=Deep.copy(alpha=.92f),shape=RoundedCornerShape(13.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Lime.copy(alpha=.45f))) {
                            Text(if(arabic) "الطلب مسجل · شارك رابط العميل من هنقرستيشن" else "Order active · share the customer link from HungerStation",color=White,fontSize=10.sp,modifier=Modifier.padding(horizontal=10.dp,vertical=8.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        else if(workActive && target!=null) TargetCard(target,clusters.size,autoMode,arabic,onNavigate={target?.let(::requestRoute)},onExclude={
                            target?.let { excludedUntil=excludedUntil+(it.id to (CourierRules.exclusionUntil(System.currentTimeMillis(),true))); prefs.edit().putString("excluded_until",JSONObject(excludedUntil.mapValues { e -> e.value.toString() }).toString()).apply();target=null;route=null;targetArrivalAt=0L;recalculate(setOf(it.id)) }
                        })
                        else if(workActive) Surface(color=Deep.copy(alpha=.90f),shape=RoundedCornerShape(12.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Cyan.copy(alpha=.35f))) {
                            Text(if(arabic) "جارٍ البحث عن أفضل تجمع في الرياض…" else "Finding the best Riyadh hotspot…",color=Cyan,fontSize=10.sp,modifier=Modifier.padding(horizontal=10.dp,vertical=7.dp))
                        }
                    }
                }
                BottomControls(
                    tracking=DriverLocation.tracking,auto=autoMode,busy=busy,workActive=workActive,orderActive=orderActive,
                    onStartWork={
                        externalNavigationActive=false;workActive=true;orderActive=false;autoMode=true;prefs.edit().putBoolean("work_active",true).putBoolean("order_active",false).putBoolean("auto_mode",true).apply();status=if(arabic) "بدأ البحث عن أقرب تجمع مطاعم" else "Finding the nearest restaurant hotspot";
                        if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) DriverLocation.start(context)
                        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
                    },
                    onStopWork={routeRequestToken+=1;busy=false;externalNavigationActive=false;workActive=false;orderActive=false;prefs.edit().putBoolean("work_active",false).putBoolean("order_active",false).apply();target=null;route=null;clusters=emptyList();targetArrivalAt=0L;map?.let { clearRouteSources(it) };DriverLocation.stop(context);status=if(arabic) "تم إيقاف العمل" else "Work stopped"},
                    onOrder={routeRequestToken+=1;busy=false;externalNavigationActive=false;orderActive=true;prefs.edit().putBoolean("order_active",true).apply();route=null;target=null;targetArrivalAt=0L;map?.let { clearRouteSources(it) };status=if(arabic) "تم تسجيل وصول الطلب؛ البحث متوقف حتى إنهاء التوصيل" else "Order received; hotspot search paused"},
                    onDelivered={routeRequestToken+=1;busy=false;externalNavigationActive=false;orderActive=false;prefs.edit().putBoolean("order_active",false).apply();target=null;route=null;targetArrivalAt=0L;map?.let { clearRouteSources(it) };status=if(arabic) "تم إنهاء التوصيل؛ يجري البحث عن تجمع جديد" else "Delivery complete; finding the next hotspot";recalculate()},
                    onManualSwitch={
                        routeRequestToken+=1;busy=false
                        val current=target
                        if(current!=null){excludedUntil=excludedUntil+(current.id to (System.currentTimeMillis()+10*60*1000));prefs.edit().putString("excluded_until",JSONObject(excludedUntil.mapValues { e -> e.value.toString() }).toString()).apply()}
                        target=null;route=null;targetArrivalAt=0L;status=if(arabic) "تم استبعاد التجمع السابق 10 دقائق؛ جارٍ اختيار بديل" else "Previous hotspot excluded for 10 minutes; finding another";recalculate(current?.let { setOf(it.id) } ?: emptySet())
                    },
                    onAuto={autoMode=it;prefs.edit().putBoolean("auto_mode",it).apply();if(it){recalculate()}},
                    onDatabaseInfo={ status="قاعدة الرياض مثبتة: ${dbStats.totalRecords} سجل · ${dbStats.activePlaces} موقع · ${dbStats.restaurants} مطعم · ${dbStats.compactHotspots} تجمع" },
                    arabic=arabic,voiceEnabled=voiceEnabled,onLanguage={arabic=it;prefs.edit().putBoolean("arabic",it).apply();speechEngine?.language=if(it) Locale("ar","SA") else Locale.US;target?.let { dest -> lastRouteAttempt=0L;route=null;requestRoute(dest) }},onVoice={voiceEnabled=it;prefs.edit().putBoolean("voice_enabled",it).apply();if(!it) speechEngine?.stop()},
                    themeMode=themeMode,onThemeMode={ val next=when(themeMode) { "auto" -> "dark"; "dark" -> "light"; else -> "auto" };themeMode=next;prefs.edit().putString("theme_mode",next).apply() }
                )
                Text("OpenFreeMap · © OpenStreetMap contributors · Overture Maps Foundation · ODbL",color=Soft.copy(alpha=.7f),fontSize=9.sp,modifier=Modifier.fillMaxWidth().padding(bottom=4.dp),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
            if(error!=null) Surface(color=Color(0xFF7D243B),shape=RoundedCornerShape(14.dp),modifier=Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp)) { Text(error!!,color=White,fontSize=11.sp,modifier=Modifier.padding(12.dp)) }
            AnimatedVisibility(visible=showPlaces,modifier=Modifier.fillMaxSize()) {
                Dialog(onDismissRequest={showPlaces=false}) {
                    Surface(shape=RoundedCornerShape(26.dp),color=Deep,modifier=Modifier.fillMaxWidth().heightIn(max=650.dp)) {
                        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Text(if(arabic) "اختيار تجمع يدوي" else "Choose a hotspot",fontSize=20.sp,fontWeight=FontWeight.Bold,color=White)
                            OutlinedTextField(value=search,onValueChange={search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,placeholder={Text(if(arabic) "فلترة التجمعات المعروضة (اختياري)" else "Filter listed hotspots (optional)")})
                            Text(if(arabic) "${clusters.size} تجمع مطاعم معتمد · ${dbStats.restaurants} مطعم من قاعدة الرياض" else "${clusters.size} mapped hotspots · ${dbStats.restaurants} Riyadh restaurants",color=Cyan,fontSize=12.sp)
                            LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                items(clusters.filter { search.isBlank() || it.places.any { p -> p.name.contains(search,true) } || it.label.contains(search,true) || it.neighborhood.contains(search,true) },key={it.id}) { c ->
                                    ClusterRow(c,DriverLocation.current?.let { ClusterEngine.distance(it.latitude,it.longitude,c.latitude,c.longitude) } ?: 0.0,arabic,onClick={
                                        target=c;targetArrivalAt=0L;showPlaces=false
                                        map?.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(LatLng(c.latitude,c.longitude),15.0))
                                        if(DriverLocation.current!=null) requestRoute(c)
                                    },onExclude={
                                        excludedUntil=excludedUntil+(c.id to CourierRules.exclusionUntil(System.currentTimeMillis(),true));prefs.edit().putString("excluded_until",JSONObject(excludedUntil.mapValues { e -> e.value.toString() }).toString()).apply();recalculate(setOf(c.id))
                                    })
                                }
                            }
                            TextButton(onClick={showPlaces=false},modifier=Modifier.align(Alignment.End)){Text("إغلاق")}
                        }
                    }
                }
            }
        }
    }
}

private fun comicArabic(instruction:String):String {
    val prefix=when {
        instruction.contains("يسار") -> "يا وحش، يسار بهدوء لا تفاجئ الرصيف. "
        instruction.contains("يمين") -> "يمين يا بطل، خل المقود يتنفس. "
        instruction.contains("دوار") -> "دوار قدامك، ادخله بالعقل مو بالحماس. "
        instruction.contains("وصلت") -> "وصلنا يا أسطورة، انزل من السيارة قبل لا تطلب منا نوصلك. "
        else -> "يا كابتن، ركّز معي ولا تخلينا نضيع. "
    }
    return prefix+instruction
}
private fun comicEnglish(instruction:String):String {
    val prefix=when {
        instruction.contains("left",true) -> "Easy tiger, take the left. The curb is not your enemy. "
        instruction.contains("right",true) -> "Right turn, captain. Smooth moves, not action-movie moves. "
        instruction.contains("roundabout",true) -> "Roundabout ahead. Keep it cool, not a merry-go-round. "
        instruction.contains("arrived",true) -> "You made it, legend. Park first, celebrate second. "
        else -> "Eyes on the road, champ. Your phone is not driving. "
    }
    return prefix+instruction
}

@Composable private fun DisposableMapLifecycle(view:MapView) {
    DisposableEffect(view) {
        view.onStart();view.onResume()
        onDispose { view.onPause();view.onStop();view.onDestroy() }
    }
}

@Composable private fun HeaderBar(status:String,stats:RiyadhDatabaseStats,arabic:Boolean) {
    Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Night,Deep,Color(0xFF063C82)))).padding(horizontal=17.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        Column {
            Text("HAMED",color=Cyan,fontSize=10.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=3.sp)
            Text("AI DELIVERY",color=White,fontSize=20.sp,fontWeight=FontWeight.Black,letterSpacing=1.sp)
        }
        Column(horizontalAlignment=Alignment.End) {
            Text(if(arabic) "مركز توجيه المندوب" else "Courier navigation",color=White,fontSize=13.sp,fontWeight=FontWeight.Bold)
            Text(status,color=Soft,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(if(arabic) "${stats.totalRecords} سجل · ${stats.restaurants} مطعم · ${stats.compactHotspots} تجمع" else "${stats.totalRecords} records · ${stats.restaurants} restaurants · ${stats.compactHotspots} hotspots",color=Cyan,fontSize=9.sp)
        }
    }
}

@Composable private fun GlowButton(symbol:String,label:String,onClick:()->Unit) {
    Surface(onClick=onClick,shape=RoundedCornerShape(15.dp),color=Deep.copy(alpha=.94f),border=androidx.compose.foundation.BorderStroke(1.dp,Cyan.copy(alpha=.55f)),shadowElevation=9.dp) {
        Row(Modifier.padding(horizontal=13.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(symbol,color=Cyan,fontSize=19.sp,fontWeight=FontWeight.Bold);Text(label,color=White,fontSize=11.sp,fontWeight=FontWeight.Bold)
        }
    }
}

@Composable private fun TargetCard(target:RestaurantCluster?,count:Int,auto:Boolean,arabic:Boolean,onNavigate:()->Unit,onExclude:()->Unit) {
    Surface(color=Deep.copy(alpha=.96f),shape=RoundedCornerShape(22.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Blue.copy(alpha=.65f)),shadowElevation=14.dp) {
        Column(Modifier.fillMaxWidth().padding(9.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()) {
                Text(if(arabic) { if(auto) "الوجهة الذكية المقترحة" else "اختيارك اليدوي" } else { if(auto) "Smart suggested hotspot" else "Manual selection" },color=Cyan,fontSize=11.sp,fontWeight=FontWeight.Bold)
                Text(if(auto)"AUTO" else "MANUAL",color=Lime,fontSize=9.sp,fontWeight=FontWeight.Black)
            }
            if(target==null) {
                Text(if(arabic) "ابدأ تحديد موقعك لاكتشاف أقرب تجمع مطاعم" else "Enable location to find the nearest restaurant hotspot",color=White,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                Text(if(arabic) "سيتم ترتيب التجمعات بحسب الكثافة والمسافة، وليس المسافة وحدها." else "Hotspots are ranked by both restaurant density and distance.",color=Soft,fontSize=10.sp)
            } else {
                Text(target.label,color=White,fontSize=14.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(if(arabic) "${target.count} مطعم · نطاق ${formatDistance(target.radiusMeters)} · ${count} تجمع متاح" else "${target.count} restaurants · ${formatDistance(target.radiusMeters)} radius · ${count} available",color=Soft,fontSize=9.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(onClick=onNavigate,modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Blue,contentColor=White),shape=RoundedCornerShape(13.dp)){Text(if(arabic) "ابدأ التوجيه" else "Start navigation")}
                    OutlinedButton(onClick=onExclude,shape=RoundedCornerShape(13.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=Cyan)){Text(if(arabic) "استبعاد" else "Exclude")}
                }
            }
        }
    }
}

@Composable private fun RouteCard(route:RoutePlan,index:Int,progressMeters:Double,target:RestaurantCluster,arabic:Boolean,waiting:Boolean,waitSeconds:Int) {
    val remaining=remainingRouteMeters(route,progressMeters)
    val total=route.distanceMeters.coerceAtLeast(1.0)
    val progress=animateFloatAsState((1.0-remaining/total).toFloat().coerceIn(0f,1f),label="route-progress")
    val etaSeconds=route.durationSeconds*(remaining/total)
    Surface(
        color=Deep.copy(alpha=.96f),
        shape=RoundedCornerShape(15.dp),
        border=androidx.compose.foundation.BorderStroke(1.dp,Cyan.copy(alpha=.55f)),
        shadowElevation=7.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Column {
                    Text(if(arabic) "المسار" else "ROUTE",color=Soft,fontSize=9.sp,fontWeight=FontWeight.Bold)
                    Text(formatDistance(total),color=White,fontSize=12.sp,fontWeight=FontWeight.Bold)
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(if(arabic) "المتبقي" else "LEFT",color=Soft,fontSize=9.sp,fontWeight=FontWeight.Bold)
                    Text(formatDistance(remaining),color=Cyan,fontSize=12.sp,fontWeight=FontWeight.Bold)
                }
                Column(horizontalAlignment=Alignment.End) {
                    Text(if(arabic) "الوقت" else "ETA",color=Soft,fontSize=9.sp,fontWeight=FontWeight.Bold)
                    Text(formatDuration(etaSeconds),color=Lime,fontSize=12.sp,fontWeight=FontWeight.Bold)
                }
            }
            LinearProgressIndicator(
                progress=progress.value,
                modifier=Modifier.fillMaxWidth().height(5.dp),
                color=Cyan,
                trackColor=White.copy(alpha=.14f)
            )
            route.alternatives.take(2).forEachIndexed { alternativeIndex, alternative ->
                val deltaMinutes=((alternative.durationSeconds-route.durationSeconds)/60.0).roundToInt()
                val label=when {
                    deltaMinutes<0 -> if(arabic) "أسرع بـ ${-deltaMinutes} د" else "${-deltaMinutes} min faster"
                    deltaMinutes>0 -> if(arabic) "أبطأ بـ $deltaMinutes د" else "$deltaMinutes min slower"
                    else -> if(arabic) "وقت مشابه" else "Similar time"
                }
                Text((if(arabic) "مسار بديل ${alternativeIndex+1}: " else "Alternative ${alternativeIndex+1}: ")+label,
                    color=Soft.copy(alpha=.92f),fontSize=9.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            val next=route.instructions.firstOrNull { it.atRouteIndex>=index }
            if(next!=null) Text(
                (if(arabic) "التالي: " else "Next: ")+next.text,
                color=White,fontSize=10.sp,fontWeight=FontWeight.Medium,
                maxLines=1,overflow=TextOverflow.Ellipsis
            )
            if(waiting) Text(
                (if(arabic) "انتظار التجمع " else "Hotspot wait ")+String.format(Locale.US,"%02d:%02d",waitSeconds/60,waitSeconds%60),
                color=Lime,fontSize=10.sp,fontWeight=FontWeight.Bold
            )
        }
    }
}

@Composable private fun BottomControls(
    tracking:Boolean,auto:Boolean,busy:Boolean,workActive:Boolean,orderActive:Boolean,
    onStartWork:()->Unit,onStopWork:()->Unit,onOrder:()->Unit,onDelivered:()->Unit,
    onManualSwitch:()->Unit,onAuto:(Boolean)->Unit,onDatabaseInfo:()->Unit,
    arabic:Boolean,voiceEnabled:Boolean,onLanguage:(Boolean)->Unit,onVoice:(Boolean)->Unit,
    themeMode:String,onThemeMode:()->Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(Night).padding(horizontal=8.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Button(
                onClick=if(workActive) onStopWork else onStartWork,
                modifier=Modifier.weight(1.1f),
                colors=ButtonDefaults.buttonColors(containerColor=if(workActive) Color(0xFFFF647C) else Lime,contentColor=Night),
                shape=RoundedCornerShape(11.dp),
                contentPadding=PaddingValues(horizontal=2.dp,vertical=7.dp)
            ) {
                Text(if(arabic) { if(workActive) "إيقاف العمل" else "بدء العمل" } else { if(workActive) "Stop work" else "Start work" },fontSize=10.sp,fontWeight=FontWeight.Bold,maxLines=1)
            }
            Button(
                onClick=onOrder,enabled=workActive && !orderActive,
                modifier=Modifier.weight(1f),
                colors=ButtonDefaults.buttonColors(containerColor=Blue,contentColor=White,disabledContainerColor=Deep),
                shape=RoundedCornerShape(11.dp),
                contentPadding=PaddingValues(horizontal=2.dp,vertical=7.dp)
            ) {
                Text(if(arabic) { if(orderActive) "تم تسجيل الطلب" else "وصلني طلب" } else { if(orderActive) "Order received" else "Got an order" },fontSize=10.sp,maxLines=1)
            }
            Button(
                onClick=onDelivered,enabled=orderActive,
                modifier=Modifier.weight(1f),
                colors=ButtonDefaults.buttonColors(containerColor=Lime,contentColor=Night,disabledContainerColor=Deep),
                shape=RoundedCornerShape(11.dp),
                contentPadding=PaddingValues(horizontal=2.dp,vertical=7.dp)
            ) {
                Text(if(arabic) "تم التوصيل" else "Delivered",fontSize=10.sp,maxLines=1)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={expanded=!expanded},contentPadding=PaddingValues(horizontal=5.dp,vertical=0.dp)) {
                Text(if(arabic) { if(expanded) "إخفاء الخيارات" else "خيارات إضافية" } else { if(expanded) "Hide options" else "More options" },color=Soft,fontSize=10.sp)
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(if(arabic) "الصوت" else "Voice",color=Soft,fontSize=10.sp)
                Switch(checked=voiceEnabled,onCheckedChange=onVoice,modifier=Modifier.height(28.dp).width(42.dp))
            }
            OutlinedButton(onClick={onLanguage(!arabic)},shape=RoundedCornerShape(9.dp),contentPadding=PaddingValues(horizontal=10.dp,vertical=3.dp)) {
                Text(if(arabic) "English" else "العربية",color=Cyan,fontSize=10.sp)
            }
        }
        AnimatedVisibility(visible=expanded) {
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                    OutlinedButton(onClick=onManualSwitch,enabled=workActive && !orderActive && !busy,modifier=Modifier.weight(1.1f),shape=RoundedCornerShape(9.dp),contentPadding=PaddingValues(horizontal=3.dp,vertical=4.dp)) {
                        Text(if(arabic) "تبديل التجمع" else "Switch hotspot",fontSize=9.sp,maxLines=1)
                    }
                    Surface(color=Deep,shape=RoundedCornerShape(9.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Blue.copy(alpha=.45f))) {
                        Row(Modifier.padding(horizontal=5.dp,vertical=1.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(if(arabic) "تلقائي" else "Auto",fontSize=9.sp,color=White)
                            Switch(checked=auto,onCheckedChange=onAuto,modifier=Modifier.height(26.dp).width(40.dp))
                        }
                    }
                    OutlinedButton(onClick=onDatabaseInfo,modifier=Modifier.weight(1f),shape=RoundedCornerShape(9.dp),contentPadding=PaddingValues(horizontal=3.dp,vertical=4.dp)) {
                        Text(if(arabic) "قاعدة الرياض" else "Riyadh DB",fontSize=9.sp,maxLines=1)
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                    OutlinedButton(onClick=onThemeMode,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(9.dp),contentPadding=PaddingValues(horizontal=8.dp,vertical=5.dp)) {
                        Text(
                            if(arabic) "المظهر: "+when(themeMode) { "dark" -> "ليلي"; "light" -> "نهاري"; else -> "تلقائي" }
                            else "Theme: "+when(themeMode) { "dark" -> "Dark"; "light" -> "Light"; else -> "Automatic" },
                            color=Cyan,fontSize=10.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable private fun ClusterRow(c:RestaurantCluster,distance:Double,arabic:Boolean,onClick:()->Unit,onExclude:()->Unit) {
    Surface(color=Night,shape=RoundedCornerShape(14.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Blue.copy(alpha=.35f))) {
        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.label,color=White,fontWeight=FontWeight.Bold,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text("${c.count} مطعم · ${formatDistance(distance)} من موقعك · نطاق ${formatDistance(c.radiusMeters)}",color=Soft,fontSize=10.sp)
                val cuisines=c.places.map { it.cuisine }.filter { it.isNotBlank() }.distinct().take(2).joinToString(" · ")
                if(cuisines.isNotBlank()) Text(cuisines,color=Cyan.copy(alpha=.8f),fontSize=9.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            TextButton(onClick=onClick){Text(if(arabic) "اختر" else "Select",color=Cyan)}
            TextButton(onClick=onExclude){Text(if(arabic) "استبعاد" else "Exclude",color=Soft,fontSize=10.sp)}
        }
    }
}

private fun createDestinationPinBitmap():Bitmap {
    val bitmap=Bitmap.createBitmap(96,128,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    val pin=Path().apply {
        moveTo(48f,124f)
        cubicTo(39f,108f,12f,78f,12f,48f)
        cubicTo(12f,27f,28f,10f,48f,10f)
        cubicTo(68f,10f,84f,27f,84f,48f)
        cubicTo(84f,78f,57f,108f,48f,124f)
        close()
    }
    val glow=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.argb(90,255,55,85);setShadowLayer(12f,0f,3f,android.graphics.Color.RED) }
    canvas.drawPath(pin,glow)
    canvas.drawPath(pin,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.WHITE;style=Paint.Style.STROKE;strokeWidth=8f })
    canvas.drawPath(pin,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.rgb(255,55,85) })
    canvas.drawCircle(48f,48f,16f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.WHITE })
    canvas.drawCircle(48f,48f,8f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.rgb(6,16,43) })
    return bitmap
}

private fun createDriverArrowBitmap():Bitmap {
    val bitmap=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    val glow=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=android.graphics.Color.argb(105,24,230,255)
        setShadowLayer(16f,0f,0f,android.graphics.Color.CYAN)
    }
    canvas.drawCircle(48f,48f,40f,glow)
    val arrow=Path().apply {
        moveTo(48f,7f)
        lineTo(79f,82f)
        lineTo(48f,65f)
        lineTo(17f,82f)
        close()
    }
    val outline=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=android.graphics.Color.WHITE
        style=Paint.Style.STROKE
        strokeWidth=5f
        strokeJoin=Paint.Join.ROUND
    }
    canvas.drawPath(arrow,outline)
    canvas.drawPath(arrow,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.rgb(8,123,255) })
    canvas.drawCircle(48f,48f,5f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.CYAN })
    return bitmap
}

private fun addMapLayers(style:Style) {
    val empty="""{"type":"FeatureCollection","features":[]}"""
    style.addImage("hamed-driver-arrow",createDriverArrowBitmap())
    style.addImage("hamed-destination-pin",createDestinationPinBitmap())
    style.addSource(GeoJsonSource("hamed-user",empty))
    style.addSource(GeoJsonSource("hamed-destination",empty))
    style.addSource(GeoJsonSource("hamed-clusters",empty))
    style.addSource(GeoJsonSource("hamed-done",empty))
    style.addSource(GeoJsonSource("hamed-left",empty))
    style.addSource(GeoJsonSource("hamed-alternatives",empty))
    style.addSource(GeoJsonSource("hamed-destination-approach",empty))
    style.addSource(GeoJsonSource("hamed-maneuvers",empty))
    style.addLayer(CircleLayer("hamed-cluster-glow","hamed-clusters").withProperties(circleRadius(17f),circleColor("#18E6FF"),circleOpacity(.22f)))
    style.addLayer(CircleLayer("hamed-cluster-dot","hamed-clusters").withProperties(circleRadius(7f),circleColor("#087BFF"),circleStrokeColor("#FFFFFF"),circleStrokeWidth(2f)))
    style.addLayer(LineLayer("hamed-route-alternatives","hamed-alternatives").withProperties(lineColor("#AAB8CF"),lineWidth(4f),lineCap("round"),lineJoin("round"),org.maplibre.android.style.layers.PropertyFactory.lineOpacity(0.38f)))
    style.addLayer(LineLayer("hamed-route-left","hamed-left").withProperties(lineColor("#087BFF"),lineWidth(6f),lineCap("round"),lineJoin("round")))
    style.addLayer(LineLayer("hamed-destination-approach","hamed-destination-approach").withProperties(lineColor("#FF3755"),lineWidth(3.5f),lineCap("round"),lineJoin("round")))
    style.addLayer(SymbolLayer("hamed-maneuver-arrows","hamed-maneuvers").withProperties(iconImage("hamed-driver-arrow"),iconSize(0.30f),iconRotate(Expression.get("bearing")),iconRotationAlignment("map"),iconAllowOverlap(true),iconIgnorePlacement(true)))
    style.addLayer(LineLayer("hamed-route-done","hamed-done").withProperties(lineColor("#18E6FF"),lineWidth(6f),lineCap("round"),lineJoin("round")))
    style.addLayer(CircleLayer("hamed-user-halo","hamed-user").withProperties(circleRadius(15f),circleColor("#18E6FF"),circleOpacity(.22f)))
    style.addLayer(SymbolLayer("hamed-user-arrow","hamed-user").withProperties(
        iconImage("hamed-driver-arrow"),iconSize(0.62f),
        iconRotate(Expression.get("bearing")),iconRotationAlignment("map"),
        iconAllowOverlap(true),iconIgnorePlacement(true)
    ))
    style.addLayer(SymbolLayer("hamed-destination-marker","hamed-destination").withProperties(
        iconImage("hamed-destination-pin"),iconSize(0.78f),iconAnchor("bottom"),
        iconAllowOverlap(true),iconIgnorePlacement(true)
    ))
}

private fun updateClusterSource(map:MapLibreMap,clusters:List<RestaurantCluster>,location:Location?,radiusMeters:Double=3000.0) {
    val features=JSONArray()
    if(location!=null) clusters.asSequence()
        .filter { ClusterEngine.distance(location.latitude,location.longitude,it.latitude,it.longitude)<=radiusMeters }
        .forEach { c ->
            val f=JSONObject().put("type","Feature").put("geometry",JSONObject().put("type","Point").put("coordinates",JSONArray().put(c.longitude).put(c.latitude)))
                .put("properties",JSONObject().put("id",c.id).put("count",c.count))
            features.put(f)
        }
    map.style?.getSourceAs<GeoJsonSource>("hamed-clusters")?.setGeoJson(JSONObject().put("type","FeatureCollection").put("features",features).toString())
}

private fun updateUserSource(map:MapLibreMap,location:Location?,heading:Float=0f) {
    val features=JSONArray()
    if(location!=null) features.put(JSONObject().put("type","Feature")
        .put("geometry",JSONObject().put("type","Point").put("coordinates",JSONArray().put(location.longitude).put(location.latitude)))
        .put("properties",JSONObject().put("bearing",heading)))
    map.style?.getSourceAs<GeoJsonSource>("hamed-user")?.setGeoJson(JSONObject().put("type","FeatureCollection").put("features",features).toString())
}

private fun updateUserSourceFrame(map:MapLibreMap,latitude:Double,longitude:Double,heading:Float) {
    val feature=JSONObject().put("type","Feature")
        .put("geometry",JSONObject().put("type","Point").put("coordinates",JSONArray().put(longitude).put(latitude)))
        .put("properties",JSONObject().put("bearing",heading))
    val collection=JSONObject().put("type","FeatureCollection").put("features",JSONArray().put(feature))
    map.style?.getSourceAs<GeoJsonSource>("hamed-user")?.setGeoJson(collection.toString())
}

private fun updateDestinationSource(map:MapLibreMap,destination:RestaurantCluster?) {
    val features=JSONArray()
    if(destination!=null) features.put(JSONObject().put("type","Feature")
        .put("geometry",JSONObject().put("type","Point").put("coordinates",JSONArray().put(destination.longitude).put(destination.latitude)))
        .put("properties",JSONObject().put("id",destination.id)))
    map.style?.getSourceAs<GeoJsonSource>("hamed-destination")?.setGeoJson(JSONObject().put("type","FeatureCollection").put("features",features).toString())
}

private fun clearRouteSources(map:MapLibreMap) {
    val empty="""{"type":"FeatureCollection","features":[]}"""
    map.style?.getSourceAs<GeoJsonSource>("hamed-done")?.setGeoJson(empty)
    map.style?.getSourceAs<GeoJsonSource>("hamed-left")?.setGeoJson(empty)
    map.style?.getSourceAs<GeoJsonSource>("hamed-alternatives")?.setGeoJson(empty)
    map.style?.getSourceAs<GeoJsonSource>("hamed-destination-approach")?.setGeoJson(empty)
    map.style?.getSourceAs<GeoJsonSource>("hamed-maneuvers")?.setGeoJson(empty)
}

private fun updateRouteSources(
    map:MapLibreMap,
    route:RoutePlan,
    progressMeters:Double,
    destination:RestaurantCluster?=null,
    motionPath:RouteMotionPath?=null,
    includeProgress:Boolean=true,
    includeStatic:Boolean=true
) {
    val points=route.coordinates
    if(points.size<2) { clearRouteSources(map);return }
    if(includeProgress) {
        val (done,left)=motionPath?.splitAtDistance(progressMeters) ?: splitRouteGeometryAtDistance(points,progressMeters)
        fun lineCollection(items:List<Pair<Double,Double>>):String {
            if(items.size<2) return """{"type":"FeatureCollection","features":[]}"""
            val coords=JSONArray();items.forEach{coords.put(JSONArray().put(it.second).put(it.first))}
            val feature=JSONObject().put("type","Feature").put("geometry",JSONObject().put("type","LineString").put("coordinates",coords)).put("properties",JSONObject())
            return JSONObject().put("type","FeatureCollection").put("features",JSONArray().put(feature)).toString()
        }
        map.style?.getSourceAs<GeoJsonSource>("hamed-done")?.setGeoJson(lineCollection(done))
        map.style?.getSourceAs<GeoJsonSource>("hamed-left")?.setGeoJson(lineCollection(left))
    }
    if(!includeStatic) return
    fun feature(items:List<Pair<Double,Double>>):JSONObject? {
        if(items.size<2) return null
        val coords=JSONArray();items.forEach{coords.put(JSONArray().put(it.second).put(it.first))}
        return JSONObject().put("type","Feature").put("geometry",JSONObject().put("type","LineString").put("coordinates",coords)).put("properties",JSONObject())
    }
    val alternativeFeatures=JSONArray()
    route.alternatives.forEach { alternative -> feature(alternative.coordinates)?.let(alternativeFeatures::put) }
    val alternatives=JSONObject().put("type","FeatureCollection").put("features",alternativeFeatures)
    map.style?.getSourceAs<GeoJsonSource>("hamed-alternatives")?.setGeoJson(alternatives.toString())
    val connector=destination?.let { buildDestinationApproachConnector(points.last(),it.latitude to it.longitude) }
    val connectorJson=JSONObject().put("type","FeatureCollection").put("features",JSONArray().apply { connector?.let { feature(it)?.let(::put) } })
    map.style?.getSourceAs<GeoJsonSource>("hamed-destination-approach")?.setGeoJson(connectorJson.toString())
    val maneuverFeatures=JSONArray()
    upcomingRouteManeuvers(route,progressMeters).forEach { maneuver ->
        val index=maneuver.atRouteIndex.coerceIn(0,points.lastIndex);val point=points[index]
        maneuverFeatures.put(JSONObject().put("type","Feature").put("geometry",JSONObject().put("type","Point").put("coordinates",JSONArray().put(point.second).put(point.first))).put("properties",JSONObject().put("bearing",routeBearing(points,index))))
    }
    map.style?.getSourceAs<GeoJsonSource>("hamed-maneuvers")?.setGeoJson(JSONObject().put("type","FeatureCollection").put("features",maneuverFeatures).toString())
}
