package com.hamed.aidelivery

import android.content.Context
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.*
import java.net.URLDecoder

data class FoodPlace(val id:String,val name:String,val latitude:Double,val longitude:Double,val kind:String,val cuisine:String="",val openingHours:String="",val deliveryCapable:Boolean=false,val takeawayCapable:Boolean=false,val priorityTier:Int=3,val brandId:String="")
data class RiyadhNeighborhood(val id:String,val name:String,val latitude:Double,val longitude:Double,val kind:String)
data class RestaurantCluster(val id:String,val latitude:Double,val longitude:Double,val places:List<FoodPlace>,val score:Double,val neighborhood:String="",val radiusMeters:Double=0.0,val clusterName:String="") {
    val count:Int get()=places.size
    val label:String get()=clusterName.ifBlank { neighborhood.ifBlank { places.firstOrNull()?.name?.let { "$it + ${count-1}" } ?: "تجمع مطاعم" } }
}
data class RouteInstruction(val text:String,val latitude:Double,val longitude:Double,val atRouteIndex:Int)
data class RouteAlternative(val coordinates:List<Pair<Double,Double>>,val distanceMeters:Double,val durationSeconds:Double)
data class RoutePlan(val coordinates: List<Pair<Double, Double>>,val distanceMeters: Double,val durationSeconds: Double,val instructions:List<RouteInstruction> = emptyList(),val alternatives:List<RouteAlternative> = emptyList())
data class RouteProgress(val segmentIndex:Int,val fraction:Double,val distanceAlongMeters:Double,val point:Pair<Double,Double>,val deviationMeters:Double,val timeMillis:Long=0L)

data class RiyadhDatabaseStats(val totalRecords:Int,val activePlaces:Int,val restaurants:Int,val restaurantClusters:Int,val compactHotspots:Int,val districts:Int)
private data class RiyadhClusterMeta(val latitude:Double,val longitude:Double,val radius:Double,val district:String,val name:String)

object DriverDatabase {
    private const val DB_ASSET="hamed_smart_delivery_riyadh.sqlite"
    private const val HASH_ASSET="hamed_smart_delivery_riyadh.sqlite.gz.sha256"
    private const val DB_FILE="hamed_riyadh_authoritative.sqlite"
    @Volatile private var master:SQLiteDatabase?=null
    @Volatile private var cachedClusters:List<RestaurantCluster> = emptyList()
    @Volatile private var stats=RiyadhDatabaseStats(0,0,0,0,0,0)

    @Synchronized fun init(context:Context) {
        if(master!=null) return
        val assetSha=runCatching { context.assets.open(HASH_ASSET).bufferedReader().use { it.readText().trim().substringBefore(" ") } }.getOrDefault("")
        val prefs=context.getSharedPreferences("riyadh_master_database",Context.MODE_PRIVATE)
        val file=context.getDatabasePath(DB_FILE)
        val installedSha=prefs.getString("sha256","")
        if(!file.exists() || assetSha.isBlank() || assetSha!=installedSha) {
            file.parentFile?.mkdirs()
            val temp=java.io.File(file.parentFile,"$DB_FILE.tmp")
            context.assets.open(DB_ASSET).use { input ->
                java.io.FileOutputStream(temp).use { output -> input.copyTo(output,1024*1024);output.fd.sync() }
            }
            if(file.exists()) file.delete()
            if(!temp.renameTo(file)) error("تعذر تثبيت قاعدة الرياض المحلية")
            prefs.edit().putString("sha256",assetSha).apply()
        }
        master=SQLiteDatabase.openDatabase(file.absolutePath,null,SQLiteDatabase.OPEN_READONLY)
        stats=readStats(master!!)
        cachedClusters=loadRestaurantClusters(master!!)
    }

    fun stats():RiyadhDatabaseStats=stats
    fun all():List<FoodPlace> {
        val db=master ?: return emptyList()
        val result=ArrayList<FoodPlace>(stats.restaurants)
        db.rawQuery("SELECT id,COALESCE(name_ar,name),latitude,longitude,category FROM places WHERE is_active=1 AND category='restaurant'",null).use { c ->
            while(c.moveToNext()) result+=FoodPlace(c.getString(0),c.getString(1),c.getDouble(2),c.getDouble(3),c.getString(4))
        }
        return result
    }
    fun allNeighborhoods():List<RiyadhNeighborhood> {
        val db=master ?: return emptyList()
        val result=mutableListOf<RiyadhNeighborhood>()
        db.rawQuery("SELECT district,AVG(latitude),AVG(longitude),COUNT(*) FROM places WHERE is_active=1 AND district IS NOT NULL AND district<>'' GROUP BY district ORDER BY COUNT(*) DESC",null).use { c ->
            while(c.moveToNext()) result+=RiyadhNeighborhood("district/"+c.getString(0),c.getString(0),c.getDouble(1),c.getDouble(2),"district")
        }
        return result
    }
    fun restaurantClusters(originLat:Double,originLon:Double,excluded:Set<String>):List<RestaurantCluster> {
        return cachedClusters.asSequence().filter { it.id !in excluded }.map { cluster ->
            val distance=ClusterEngine.distance(originLat,originLon,cluster.latitude,cluster.longitude)
            val score=CourierRules.priorityHotspotScore(cluster.places,cluster.radiusMeters,distance)
            cluster.copy(score=score)
        }.sortedByDescending { it.score }.toList()
    }
    private fun loadRestaurantClusters(db:SQLiteDatabase):List<RestaurantCluster> {
        val grouped=LinkedHashMap<String,MutableList<FoodPlace>>()
        val metadata=HashMap<String,RiyadhClusterMeta>()
        val hasPriorityTier=db.rawQuery("PRAGMA table_info(brands)",null).use { cursor ->
            var found=false
            while(cursor.moveToNext()) if(cursor.getString(1)=="priority_tier") found=true
            found
        }
        val sql=if(hasPriorityTier) """SELECT c.cluster_id,c.center_latitude,c.center_longitude,c.radius_m,c.district,c.name,
                    p.id,COALESCE(p.name_ar,p.name),p.latitude,p.longitude,p.category,
                    COALESCE(b.priority_tier,3),COALESCE(b.id,'')
                   FROM food_density_clusters_v3 c
                   JOIN food_density_cluster_members_v3 m ON m.cluster_id=c.cluster_id
                   JOIN places p ON p.id=m.place_id
                   LEFT JOIN brand_place_links bl ON bl.place_id=p.id
                   LEFT JOIN brands b ON b.id=bl.brand_id
                   WHERE c.category='restaurant' AND p.is_active=1
                   ORDER BY c.cluster_id""" else """SELECT c.cluster_id,c.center_latitude,c.center_longitude,c.radius_m,c.district,c.name,
                    p.id,COALESCE(p.name_ar,p.name),p.latitude,p.longitude,p.category,
                    3,COALESCE(b.id,'')
                   FROM food_density_clusters_v3 c
                   JOIN food_density_cluster_members_v3 m ON m.cluster_id=c.cluster_id
                   JOIN places p ON p.id=m.place_id
                   LEFT JOIN brand_place_links bl ON bl.place_id=p.id
                   LEFT JOIN brands b ON b.id=bl.brand_id
                   WHERE c.category='restaurant' AND p.is_active=1
                   ORDER BY c.cluster_id"""
        db.rawQuery(sql,null).use { c ->
            while(c.moveToNext()) {
                val id=c.getString(0)
                if(!metadata.containsKey(id)) metadata[id]=RiyadhClusterMeta(c.getDouble(1),c.getDouble(2),c.getDouble(3),c.getString(4).orEmpty(),c.getString(5).orEmpty())
                grouped.getOrPut(id){mutableListOf()}.add(FoodPlace(c.getString(6),c.getString(7),c.getDouble(8),c.getDouble(9),c.getString(10),priorityTier=c.getInt(11),brandId=c.getString(12)))
            }
        }
        return grouped.mapNotNull { (id,members) ->
            val row=metadata[id] ?: return@mapNotNull null
            RestaurantCluster(id,row.latitude,row.longitude,members,0.0,row.district,row.radius,row.name)
        }
    }
    private fun readStats(db:SQLiteDatabase):RiyadhDatabaseStats {
        fun count(sql:String)=db.rawQuery(sql,null).use { if(it.moveToFirst()) it.getInt(0) else 0 }
        val tables=listOf("data_sources","places","place_observations","brands","brand_aliases","brand_place_links","restaurant_clusters","restaurant_cluster_members","food_density_clusters_v2","food_density_cluster_members_v2","food_density_clusters_v3","food_density_cluster_members_v3")
        val total=tables.sumOf { table -> count("SELECT COUNT(*) FROM $table") }
        return RiyadhDatabaseStats(total,count("SELECT COUNT(*) FROM places WHERE is_active=1"),count("SELECT COUNT(*) FROM places WHERE is_active=1 AND category='restaurant'"),count("SELECT COUNT(*) FROM restaurant_clusters"),count("SELECT COUNT(*) FROM food_density_clusters_v3 WHERE category='restaurant'"),count("SELECT COUNT(DISTINCT district) FROM places WHERE is_active=1 AND district IS NOT NULL AND district<>''"))
    }
    fun replace(items:List<FoodPlace>,areas:List<RiyadhNeighborhood>) {
        // The authoritative Riyadh database is immutable in the app. OSM refreshes must never overwrite it.
    }
}

object RiyadhFoodSource {
    private const val QUERY = """[out:json][timeout:45];(
      node["amenity"~"^(restaurant|fast_food|cafe|food_court|ice_cream)$"](24.35,46.25,25.15,47.20);
      node["shop"="bakery"](24.35,46.25,25.15,47.20);
      way["amenity"~"^(restaurant|fast_food|cafe|food_court|ice_cream)$"](24.35,46.25,25.15,47.20);
      way["shop"="bakery"](24.35,46.25,25.15,47.20);
      relation["amenity"~"^(restaurant|fast_food|cafe|food_court|ice_cream)$"](24.35,46.25,25.15,47.20);
      node["place"~"^(suburb|neighbourhood|quarter)$"](24.35,46.25,25.15,47.20);
      way["place"~"^(suburb|neighbourhood|quarter)$"](24.35,46.25,25.15,47.20);
      relation["place"~"^(suburb|neighbourhood|quarter)$"](24.35,46.25,25.15,47.20);
    );out center tags;"""
    private val client = OkHttpClient.Builder().connectTimeout(20,TimeUnit.SECONDS).readTimeout(60,TimeUnit.SECONDS).callTimeout(75,TimeUnit.SECONDS).build()
    suspend fun refresh(): List<FoodPlace> = withContext(Dispatchers.IO) {
        val body = FormBody.Builder().add("data", QUERY).build()
        val request = Request.Builder().url("https://overpass-api.de/api/interpreter").header("User-Agent","Hamed-AI-Delivery/0.2 (Riyadh courier map)").post(body).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("مصدر بيانات المطاعم غير متاح (${response.code})")
            val json = JSONObject(response.body?.string() ?: error("استجابة فارغة"))
            val arr = json.optJSONArray("elements") ?: return@withContext emptyList()
            val result = ArrayList<FoodPlace>(arr.length())
            val areas = ArrayList<RiyadhNeighborhood>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val tags = item.optJSONObject("tags") ?: continue
                val center = item.optJSONObject("center")
                val lat = if (item.has("lat")) item.optDouble("lat") else center?.optDouble("lat") ?: continue
                val lon = if (item.has("lon")) item.optDouble("lon") else center?.optDouble("lon") ?: continue
                if (!lat.isFinite() || !lon.isFinite()) continue
                val id="${item.optString("type")}/${item.optLong("id")}"
                val name=tags.optString("name:ar").ifBlank { tags.optString("name") }
                val placeType=tags.optString("place")
                if(placeType.isNotBlank()) {
                    if(name.isNotBlank()) areas+=RiyadhNeighborhood(id,name,lat,lon,placeType)
                    continue
                }
                val foodName=name.ifBlank { tags.optString("cuisine").ifBlank { "مطعم بدون اسم" } }
                val kind=tags.optString("amenity").ifBlank { tags.optString("shop","restaurant") }
                result += FoodPlace(id,foodName,lat,lon,kind,tags.optString("cuisine"),tags.optString("opening_hours"),tags.optString("delivery").equals("yes",true),tags.optString("takeaway").equals("yes",true))
            }
            result.distinctBy { it.id }.also { DriverDatabase.replace(it,areas) }
        }
    }
}

data class FilteredGpsFix(val latitude:Double,val longitude:Double,val bearing:Float,val speed:Float,val accuracy:Float,val timeMillis:Long)

/** Signed shortest turn from one compass heading to another, in [-180, 180]. */
fun shortestHeadingDelta(from:Float,to:Float):Float = ((to-from+540f)%360f)-180f

/** Great-circle projection used only to bridge short gaps between accepted GPS fixes. */
fun projectGpsCoordinate(lat:Double,lon:Double,heading:Float,distanceMeters:Double):Pair<Double,Double> {
    val distance=distanceMeters.coerceIn(0.0,75.0)
    val radius=6_371_000.0
    val bearing=Math.toRadians(heading.toDouble())
    val latitude=Math.toRadians(lat)
    val angular=distance/radius
    val nextLatitude=asin(sin(latitude)*cos(angular)+cos(latitude)*sin(angular)*cos(bearing))
    val nextLongitude=Math.toRadians(lon)+atan2(
        sin(bearing)*sin(angular)*cos(latitude),
        cos(angular)-sin(latitude)*sin(nextLatitude)
    )
    return Math.toDegrees(nextLatitude) to Math.toDegrees(nextLongitude)
}

/** Rejects implausible GPS jumps, predicts short motion, and smoothly corrects toward each accepted fix. */
class GpsMotionFilter {
    private var initialized=false
    private var latitude=0.0
    private var longitude=0.0
    private var bearing=0f
    private var speed=0f
    private var lastTime=0L
    private var lastRawLat=0.0
    private var lastRawLon=0.0
    private var compassBearing:Float?=null
    private var compassTimestamp=0L

    /** Feed Android's rotation-vector heading; stale readings are ignored automatically. */
    @Synchronized fun setCompassHeading(heading:Float,timeMillis:Long) {
        if(heading.isFinite()) { compassBearing=(heading%360f+360f)%360f; compassTimestamp=timeMillis }
    }

    @Synchronized fun update(rawLatitude:Double,rawLongitude:Double,accuracy:Float,timeMillis:Long,rawBearing:Float?=null,rawSpeed:Float?=null):FilteredGpsFix? {
        if(!rawLatitude.isFinite() || !rawLongitude.isFinite() || rawLatitude !in -90.0..90.0 || rawLongitude !in -180.0..180.0) return null
        if(accuracy>100f) return if(initialized) snapshot(accuracy,timeMillis) else null
        if(!initialized) {
            initialized=true;latitude=rawLatitude;longitude=rawLongitude
            bearing=rawBearing ?: 0f
            speed=rawSpeed ?: 0f
            lastRawLat=rawLatitude;lastRawLon=rawLongitude;lastTime=timeMillis
            return snapshot(accuracy,timeMillis)
        }
        val dt=((timeMillis-lastTime).coerceAtLeast(1L))/1000.0
        val measured=ClusterEngine.distance(lastRawLat,lastRawLon,rawLatitude,rawLongitude)
        val plausible=(maxOf(35.0,(speed.coerceAtLeast(2f)*dt*2.8)+accuracy*1.8)).coerceAtMost(180.0)
        if(dt<4.0 && measured>plausible) return snapshot(accuracy,timeMillis)

        // GPS fixes often wander several metres sideways even on a straight road.
        // Predict from the filtered motion first, then only apply a measured correction
        // when it is larger than the accuracy-dependent noise band.
        val elapsed=dt.coerceIn(0.05,2.0)
        val displacementSpeed=(measured/elapsed).coerceIn(0.0,45.0).toFloat()
        val reportedSpeed=rawSpeed?.takeIf { it.isFinite() && it>0.6f }
        val derivedSpeed=(reportedSpeed ?: displacementSpeed).coerceIn(0f,45f)
        val gpsCourse=if(rawBearing!=null && derivedSpeed>1.2f) rawBearing else bearingBetweenGps(lastRawLat,lastRawLon,rawLatitude,rawLongitude)
        val freshCompass=compassBearing?.takeIf { timeMillis>=compassTimestamp && timeMillis-compassTimestamp<=2500L }
        val usingCompass=freshCompass!=null && derivedSpeed<2.8f
        val measuredBearing=if(usingCompass) freshCompass!! else gpsCourse
        val predicted=if(elapsed<=2.0 && speed>0.65f) projectGps(latitude,longitude,bearing,speed*elapsed) else latitude to longitude
        val residual=ClusterEngine.distance(predicted.first,predicted.second,rawLatitude,rawLongitude)
        val accuracyBand=accuracy.coerceIn(4f,35f).toDouble()
        val noiseDeadband=(accuracyBand*0.38).coerceIn(1.8,9.0)
        val weight=(0.30-(accuracyBand-4.0)*0.0055).coerceIn(0.13,0.30)
        if(derivedSpeed<0.8f && residual<=noiseDeadband*1.6) {
            // Hold position while stationary; GPS drift must not make the arrow vibrate.
            latitude=predicted.first
            longitude=predicted.second
        } else if(residual>noiseDeadband) {
            val correctionScale=(residual.coerceAtMost(accuracyBand*2.0)/residual).coerceAtLeast(0.0)
            latitude=predicted.first+(rawLatitude-predicted.first)*weight*correctionScale
            longitude=predicted.second+(rawLongitude-predicted.second)*weight*correctionScale
        } else {
            latitude=predicted.first
            longitude=predicted.second
        }
        val headingDelta=shortestHeadingDelta(bearing,measuredBearing)
        val headingWeight=if(usingCompass) 0.20f else if(derivedSpeed>2f) 0.16f else 0.08f
        bearing=(bearing+headingDelta*headingWeight+360f)%360f
        speed=(speed*0.72f+derivedSpeed*0.28f).coerceIn(0f,45f)
        lastRawLat=rawLatitude;lastRawLon=rawLongitude;lastTime=timeMillis
        return snapshot(accuracy,timeMillis)
    }
    private fun snapshot(accuracy:Float,time:Long)=FilteredGpsFix(latitude,longitude,bearing,speed,accuracy,time)
    private fun bearingBetweenGps(aLat:Double,aLon:Double,bLat:Double,bLon:Double):Float {
        val p1=Math.toRadians(aLat);val p2=Math.toRadians(bLat);val dl=Math.toRadians(bLon-aLon)
        return ((Math.toDegrees(atan2(sin(dl)*cos(p2),cos(p1)*sin(p2)-sin(p1)*cos(p2)*cos(dl)))+360.0)%360.0).toFloat()
    }
    private fun projectGps(lat:Double,lon:Double,heading:Float,distance:Double):Pair<Double,Double> {
        val r=6371000.0;val br=Math.toRadians(heading.toDouble());val p=Math.toRadians(lat)
        val p2=asin(sin(p)*cos(distance/r)+cos(p)*sin(distance/r)*cos(br))
        val l2=Math.toRadians(lon)+atan2(sin(br)*sin(distance/r)*cos(p),cos(distance/r)-sin(p)*sin(p2))
        return Math.toDegrees(p2) to Math.toDegrees(l2)
    }
}

object OffRouteRules {
    const val CONSECUTIVE_DEVIATION_METERS=28.0
    const val IMMEDIATE_DEVIATION_METERS=65.0
    const val MIN_ACCURACY_FOR_IMMEDIATE_METERS=25.0
    const val COOLDOWN_MS=5_000L

    fun shouldReroute(deviationMeters:Double,accuracyMeters:Double,consecutiveFixes:Int,elapsedSinceLastRerouteMs:Long):Boolean {
        if(elapsedSinceLastRerouteMs<COOLDOWN_MS || accuracyMeters>35.0) return false
        val sustained=deviationMeters>CONSECUTIVE_DEVIATION_METERS && consecutiveFixes>=2
        val immediate=deviationMeters>IMMEDIATE_DEVIATION_METERS && accuracyMeters<=MIN_ACCURACY_FOR_IMMEDIATE_METERS
        return sustained || immediate
    }
}

object CourierRules {
    const val WAIT_WITHOUT_ORDER_MS=5*60*1000L
    const val AUTOMATIC_EXCLUSION_MS=15*60*1000L
    const val MANUAL_EXCLUSION_MS=10*60*1000L
    const val ARRIVAL_RADIUS_METERS=120.0
    const val ARRIVAL_RESET_RADIUS_METERS=220.0
    fun waitExpired(arrivalAt:Long,now:Long,orderActive:Boolean):Boolean =
        !orderActive && arrivalAt>0L && now-arrivalAt>=WAIT_WITHOUT_ORDER_MS
    fun exclusionUntil(now:Long,manual:Boolean):Long =
        now+if(manual) MANUAL_EXCLUSION_MS else AUTOMATIC_EXCLUSION_MS
    fun arrivalRadiusMeters(clusterRadiusMeters:Double):Double = maxOf(ARRIVAL_RADIUS_METERS,minOf(350.0,clusterRadiusMeters.coerceAtLeast(0.0)*0.65))
    fun resetRadiusMeters(clusterRadiusMeters:Double):Double = arrivalRadiusMeters(clusterRadiusMeters)+100.0
    fun hotspotScore(count:Int,radiusMeters:Double,distanceMeters:Double):Double {
        if(count<=0) return 0.0
        val density=ln(count.toDouble()+1.0)
        val compactness=1.0/(1.0+(radiusMeters/300.0).coerceAtLeast(0.0))
        return density*compactness*1000.0/(distanceMeters.coerceAtLeast(0.0)+500.0)
    }

    /**
     * Brand recognition is a public-directory signal, not a live-demand estimate.
     * Only branches linked by the database's exact alias/source-brand matching are counted.
     * Tier 1/2 brands can outweigh a nearer cluster of unclassified venues, while distance,
     * compactness and cluster size remain in the base score.
     */
    fun priorityHotspotScore(places:List<FoodPlace>,radiusMeters:Double,distanceMeters:Double):Double {
        if(places.isEmpty()) return 0.0
        val tier1=places.count { it.priorityTier==1 }
        val tier2=places.count { it.priorityTier==2 }
        val tier3=places.count { it.priorityTier==3 && it.brandId.isNotBlank() }
        val knownBrands=places.filter { it.priorityTier in 1..3 && it.brandId.isNotBlank() }
            .map { it.brandId }.distinct().size
        val distinctBonus=(knownBrands-1).coerceAtLeast(0)*0.35
        val multiplier=1.0+tier1*2.5+tier2*1.25+tier3*0.10+distinctBonus
        return hotspotScore(places.size,radiusMeters,distanceMeters)*multiplier
    }
}

object ClusterEngine {
    // Spatial grid + union-find avoids an O(n²) all-pairs scan on the full Riyadh dataset.
    fun build(places:List<FoodPlace>,originLat:Double,originLon:Double,excluded:Set<String>,neighborhoods:List<RiyadhNeighborhood> = emptyList()):List<RestaurantCluster> {
        if(places.isEmpty()) return emptyList()
        val parent=IntArray(places.size){it}
        val rank=IntArray(places.size)
        fun root(value:Int):Int {
            var x=value
            while(parent[x]!=x) { parent[x]=parent[parent[x]];x=parent[x] }
            return x
        }
        fun join(a:Int,b:Int) {
            var ra=root(a);var rb=root(b)
            if(ra==rb) return
            if(rank[ra]<rank[rb]) { val t=ra;ra=rb;rb=t }
            parent[rb]=ra
            if(rank[ra]==rank[rb]) rank[ra]++
        }
        val cellLat=0.00315
        val cellLon=0.00345
        val grid=HashMap<Pair<Int,Int>,MutableList<Int>>()
        places.forEachIndexed { i,p ->
            val gx=floor(p.latitude/cellLat).toInt()
            val gy=floor(p.longitude/cellLon).toInt()
            for(dx in -2..2) for(dy in -2..2) {
                grid[gx+dx to gy+dy]?.forEach { j ->
                    val q=places[j]
                    if(distance(p.latitude,p.longitude,q.latitude,q.longitude)<=350.0) join(i,j)
                }
            }
            grid.getOrPut(gx to gy){mutableListOf()}.add(i)
        }
        val groups=LinkedHashMap<Int,MutableList<FoodPlace>>()
        places.forEachIndexed { i,p -> groups.getOrPut(root(i)){mutableListOf()}.add(p) }
        return groups.values.asSequence().filter { it.size>=2 }.mapNotNull { nearby ->
            val lat=nearby.map { it.latitude }.average()
            val lon=nearby.map { it.longitude }.average()
            val id=nearby.map { it.id }.sorted().joinToString("|").hashCode().toUInt().toString(16)
            if(id in excluded) null else {
                val meters=distance(originLat,originLon,lat,lon)
                val courierReady=nearby.count { it.deliveryCapable || it.takeawayCapable }
                val score=(nearby.size.toDouble()+courierReady*0.25)*100.0/(1.0+meters/1000.0)
                val area=neighborhoods.minByOrNull { distance(lat,lon,it.latitude,it.longitude) }
                    ?.takeIf { distance(lat,lon,it.latitude,it.longitude)<1800.0 }?.name.orEmpty()
                RestaurantCluster(id,lat,lon,nearby,score,area)
            }
        }.sortedByDescending { it.score }.toList()
    }
    fun distance(aLat:Double,aLon:Double,bLat:Double,bLon:Double):Double {
        val r=6371000.0;val dLat=Math.toRadians(bLat-aLat);val dLon=Math.toRadians(bLon-aLon)
        val x=sin(dLat/2).pow(2)+cos(Math.toRadians(aLat))*cos(Math.toRadians(bLat))*sin(dLon/2).pow(2)
        return 2*r*asin(sqrt(x.coerceIn(0.0,1.0)))
    }
}


private fun routeCumulativeDistances(route:List<Pair<Double,Double>>):DoubleArray {
    val cumulative=DoubleArray(route.size)
    for(i in 1 until route.size) {
        val a=route[i-1];val b=route[i]
        cumulative[i]=cumulative[i-1]+ClusterEngine.distance(a.first,a.second,b.first,b.second)
    }
    return cumulative
}

fun routeProgressAtDistance(route:List<Pair<Double,Double>>,distanceMeters:Double):RouteProgress {
    if(route.isEmpty()) return RouteProgress(0,0.0,0.0,0.0 to 0.0,Double.MAX_VALUE)
    if(route.size==1) return RouteProgress(0,0.0,0.0,route.first(),0.0)
    val cumulative=routeCumulativeDistances(route)
    val d=distanceMeters.coerceIn(0.0,cumulative.last())
    var segment=0
    while(segment<route.lastIndex-1 && cumulative[segment+1]<d) segment++
    val length=(cumulative[segment+1]-cumulative[segment]).coerceAtLeast(0.000001)
    val fraction=((d-cumulative[segment])/length).coerceIn(0.0,1.0)
    val a=route[segment];val b=route[segment+1]
    val point=(a.first+(b.first-a.first)*fraction) to (a.second+(b.second-a.second)*fraction)
    return RouteProgress(segment,fraction,d,point,0.0)
}

/** Splits the route without dropping any road vertex behind the moving position. */
fun splitRouteGeometryAtDistance(
    route:List<Pair<Double,Double>>,
    distanceMeters:Double
):Pair<List<Pair<Double,Double>>,List<Pair<Double,Double>>> {
    if(route.isEmpty()) return emptyList<Pair<Double,Double>>() to emptyList()
    if(route.size==1) return route to route
    val progress=routeProgressAtDistance(route,distanceMeters)
    val completed=route.take(progress.segmentIndex+1)+progress.point
    val remaining=listOf(progress.point)+route.drop(progress.segmentIndex+1)
    return completed to remaining
}

fun maneuverVoiceLeadMeters(speedMetersPerSecond:Float):Double =
    (speedMetersPerSecond.coerceIn(0f,45f).toDouble()*8.0).coerceIn(35.0,180.0)

fun routeDistanceToInstruction(route:RoutePlan,progressMeters:Double,instruction:RouteInstruction):Double? {
    if(route.coordinates.size<2) return null
    val cumulative=routeCumulativeDistances(route.coordinates)
    val index=instruction.atRouteIndex
    if(index !in cumulative.indices) return null
    return (cumulative[index]-progressMeters.coerceAtLeast(0.0)).coerceAtLeast(0.0)
}

fun resolveDarkTheme(mode:String,hour:Int):Boolean = when(mode.lowercase()) {
    "dark","night" -> true
    "light","day" -> false
    else -> hour !in 6..17
}

/** Visual-only prediction bounded along the actual route polyline. */
fun predictedRouteDisplayDistance(progressMeters:Double,speedMetersPerSecond:Float,horizonSeconds:Double=0.25):Double {
 val horizon=horizonSeconds.coerceIn(0.0,0.5); val speed=speedMetersPerSecond.coerceIn(0f,45f).toDouble()
 return progressMeters.coerceAtLeast(0.0)+speed*horizon
}
fun buildDestinationApproachConnector(routeEnd:Pair<Double,Double>,destination:Pair<Double,Double>,maxDistanceMeters:Double=350.0):List<Pair<Double,Double>>? {
 val gap=ClusterEngine.distance(routeEnd.first,routeEnd.second,destination.first,destination.second)
 if(!gap.isFinite() || gap<2.0 || gap>maxDistanceMeters.coerceAtLeast(2.0)) return null
 return listOf(routeEnd,destination)
}
fun upcomingRouteManeuvers(route:RoutePlan,progressMeters:Double,lookAheadMeters:Double=500.0):List<RouteInstruction> {
 if(route.coordinates.size<2) return emptyList()
 val cumulative=routeCumulativeDistances(route.coordinates)
 return route.instructions.filter { i -> val index=i.atRouteIndex; if(index !in cumulative.indices) false else { val ahead=cumulative[index]-progressMeters.coerceAtLeast(0.0); ahead>=-8.0 && ahead<=lookAheadMeters.coerceAtLeast(0.0) } }
}

/**
 * Suppress small forward GPS noise and cap implausible progress bursts before animation.
 * Progress remains monotonic, while the accepted step is blended by fix accuracy.
 */
fun stabilizeForwardRouteProgress(
    route:List<Pair<Double,Double>>,
    previous:RouteProgress?,
    candidate:RouteProgress,
    speedMetersPerSecond:Float,
    accuracyMeters:Float,
    timeMillis:Long
):RouteProgress {
    if(previous==null) return candidate.copy(timeMillis=timeMillis)
    val dt=if(previous.timeMillis>0L) ((timeMillis-previous.timeMillis).coerceAtLeast(1L)/1000.0).coerceIn(0.1,3.0) else 0.7
    val accuracy=accuracyMeters.coerceIn(4f,35f).toDouble()
    val rawDelta=(candidate.distanceAlongMeters-previous.distanceAlongMeters).coerceAtLeast(0.0)
    val noiseFloor=(accuracy*0.16).coerceIn(1.2,4.5)
    if(rawDelta<noiseFloor) {
        return previous.copy(deviationMeters=candidate.deviationMeters,timeMillis=timeMillis)
    }
    val plausibleAdvance=(speedMetersPerSecond.coerceIn(0f,45f).toDouble()*dt*1.9+accuracy*0.45+2.0)
        .coerceIn(3.0,45.0)
    val boundedDelta=rawDelta.coerceAtMost(plausibleAdvance)
    val alpha=(0.78-accuracy*0.009).coerceIn(0.46,0.75)
    val stableDistance=previous.distanceAlongMeters+boundedDelta*alpha
    val point=routeProgressAtDistance(route,stableDistance)
    return point.copy(deviationMeters=candidate.deviationMeters,timeMillis=timeMillis)
}

fun routeLengthMeters(route:List<Pair<Double,Double>>):Double =
    if(route.size<2) 0.0 else routeCumulativeDistances(route).last()

/**
 * Immutable, precomputed route geometry for per-frame navigation.
 * The old frame loop recalculated every segment distance repeatedly for each
 * heading sample; this index computes cumulative distances once and uses binary search.
 */
class RouteMotionPath(val coordinates:List<Pair<Double,Double>>) {
    private val cumulative=routeCumulativeDistances(coordinates)
    val lengthMeters:Double get()=cumulative.lastOrNull() ?: 0.0

    fun progressAtDistance(distanceMeters:Double):RouteProgress {
        if(coordinates.isEmpty()) return RouteProgress(0,0.0,0.0,0.0 to 0.0,Double.MAX_VALUE)
        if(coordinates.size==1) return RouteProgress(0,0.0,0.0,coordinates.first(),0.0)
        val d=distanceMeters.coerceIn(0.0,lengthMeters)
        var low=0
        var high=cumulative.lastIndex
        while(low<high) {
            val mid=(low+high) ushr 1
            if(cumulative[mid]<d) low=mid+1 else high=mid
        }
        val segment=(low-1).coerceIn(0,coordinates.lastIndex-1)
        val segmentLength=(cumulative[segment+1]-cumulative[segment]).coerceAtLeast(0.000001)
        val fraction=((d-cumulative[segment])/segmentLength).coerceIn(0.0,1.0)
        val a=coordinates[segment];val b=coordinates[segment+1]
        val point=(a.first+(b.first-a.first)*fraction) to (a.second+(b.second-a.second)*fraction)
        return RouteProgress(segment,fraction,d,point,0.0)
    }

    fun bearingAtDistance(distanceMeters:Double,fallback:Float=0f):Float {
        if(coordinates.size<2) return fallback
        return routeBearing(coordinates,progressAtDistance(distanceMeters).segmentIndex,fallback)
    }

    fun adaptiveBearing(distanceMeters:Double,speedMetersPerSecond:Float,fallback:Float=0f):Float {
        if(coordinates.size<2) return fallback
        val speed=speedMetersPerSecond.coerceIn(0f,45f).toDouble()
        val behind=(2.0+speed*0.18).coerceIn(2.0,8.0)
        val ahead=(5.0+speed*0.72).coerceIn(5.0,22.0)
        val samples=listOf(
            (distanceMeters-behind) to 0.6,
            (distanceMeters-behind*0.45) to 1.0,
            distanceMeters to 2.0,
            (distanceMeters+ahead*0.25) to 2.0,
            (distanceMeters+ahead*0.62) to 1.2,
            (distanceMeters+ahead) to 0.6
        )
        var x=0.0
        var y=0.0
        for((sampleDistance,weight) in samples) {
            val angle=Math.toRadians(bearingAtDistance(sampleDistance,fallback).toDouble())
            x+=kotlin.math.sin(angle)*weight
            y+=kotlin.math.cos(angle)*weight
        }
        if(kotlin.math.hypot(x,y)<1e-8) return bearingAtDistance(distanceMeters,fallback)
        return ((Math.toDegrees(kotlin.math.atan2(x,y))+360.0)%360.0).toFloat()
    }

    fun splitAtDistance(distanceMeters:Double):Pair<List<Pair<Double,Double>>,List<Pair<Double,Double>>> {
        if(coordinates.isEmpty()) return emptyList<Pair<Double,Double>>() to emptyList()
        if(coordinates.size==1) return coordinates to coordinates
        val progress=progressAtDistance(distanceMeters)
        return (coordinates.take(progress.segmentIndex+1)+progress.point) to
            (listOf(progress.point)+coordinates.drop(progress.segmentIndex+1))
    }
}

data class ContinuousMotionFrame(val distanceAlongMeters:Double,val heading:Float)

/**
 * Frame-clock motion predictor. A GPS fix retargets the current predicted trajectory;
 * it never teleports the displayed position. Small corrections are eased over 650 ms
 * while velocity continues between fixes.
 */
class ContinuousNavigationMotion {
    private var initialized=false
    private var anchorDistance=0.0
    private var anchorHeading=0f
    private var anchorSpeed=0.0
    private var anchorTimeMillis=0L
    private var distanceCorrection=0.0
    private var headingCorrection=0f
    private val correctionDurationSeconds=0.65

    @Synchronized fun reset(distanceMeters:Double,speedMetersPerSecond:Float,heading:Float,timeMillis:Long) {
        initialized=true
        anchorDistance=distanceMeters.coerceAtLeast(0.0)
        anchorHeading=((heading%360f)+360f)%360f
        anchorSpeed=speedMetersPerSecond.coerceIn(0f,45f).toDouble()
        anchorTimeMillis=timeMillis
        distanceCorrection=0.0
        headingCorrection=0f
    }

    @Synchronized fun updateFix(distanceMeters:Double,speedMetersPerSecond:Float,heading:Float,timeMillis:Long) {
        if(!initialized) {
            reset(distanceMeters,speedMetersPerSecond,heading,timeMillis)
            return
        }
        val current=frame(timeMillis)
        anchorDistance=current.distanceAlongMeters
        anchorHeading=current.heading
        anchorTimeMillis=timeMillis
        anchorSpeed=speedMetersPerSecond.coerceIn(0f,45f).toDouble()
        val maxCorrection=maxOf(3.0,anchorSpeed*0.9+2.0)
        distanceCorrection=(distanceMeters.coerceAtLeast(0.0)-anchorDistance).coerceIn(-maxCorrection,maxCorrection)
        headingCorrection=shortestHeadingDelta(anchorHeading,((heading%360f)+360f)%360f)
    }

    @Synchronized fun frame(timeMillis:Long):ContinuousMotionFrame {
        if(!initialized) return ContinuousMotionFrame(0.0,0f)
        val elapsed=((timeMillis-anchorTimeMillis).coerceAtLeast(0L)/1000.0).coerceAtMost(1.5)
        val progress=(elapsed/correctionDurationSeconds).coerceIn(0.0,1.0)
        val eased=progress*progress*(3.0-2.0*progress)
        val distance=anchorDistance+anchorSpeed*elapsed+distanceCorrection*eased
        val heading=(((anchorHeading.toDouble()+headingCorrection.toDouble()*eased)%360.0+360.0)%360.0).toFloat()
        return ContinuousMotionFrame(distance.coerceAtLeast(0.0),heading)
    }
}

fun matchForwardRouteProgress(route:List<Pair<Double,Double>>,latitude:Double,longitude:Double,previous:RouteProgress?=null):RouteProgress {
    if(route.isEmpty()) return RouteProgress(0,0.0,0.0,latitude to longitude,Double.MAX_VALUE)
    if(route.size==1) return RouteProgress(0,0.0,0.0,route.first(),ClusterEngine.distance(latitude,longitude,route[0].first,route[0].second))
    val cumulative=routeCumulativeDistances(route)
    val start=previous?.segmentIndex?.coerceIn(0,route.lastIndex-1) ?: 0
    val end=(start+120).coerceAtMost(route.lastIndex-1)
    val metersPerLat=111320.0
    val metersPerLon=111320.0*cos(Math.toRadians(latitude)).coerceAtLeast(0.01)
    var bestDistance=Double.MAX_VALUE
    var bestAlong=previous?.distanceAlongMeters ?: 0.0
    var bestSegment=start
    var bestFraction=previous?.fraction ?: 0.0
    var bestPoint=previous?.point ?: route.first()
    for(i in start..end) {
        val a=route[i];val b=route[i+1]
        val ax=(a.second-longitude)*metersPerLon;val ay=(a.first-latitude)*metersPerLat
        val bx=(b.second-longitude)*metersPerLon;val by=(b.first-latitude)*metersPerLat
        val dx=bx-ax;val dy=by-ay;val denom=dx*dx+dy*dy
        var t=if(denom<0.001) 0.0 else (-(ax*dx+ay*dy)/denom).coerceIn(0.0,1.0)
        val segmentLength=(cumulative[i+1]-cumulative[i]).coerceAtLeast(0.000001)
        if(previous!=null) t=max(t,((previous.distanceAlongMeters-cumulative[i])/segmentLength).coerceIn(0.0,1.0))
        val px=ax+t*dx;val py=ay+t*dy
        val distanceSquared=px*px+py*py
        val along=cumulative[i]+segmentLength*t
        if(distanceSquared<bestDistance-0.01 || (abs(distanceSquared-bestDistance)<=0.01 && along<bestAlong)) {
            bestDistance=distanceSquared;bestAlong=along;bestSegment=i;bestFraction=t
            bestPoint=(a.first+(b.first-a.first)*t) to (a.second+(b.second-a.second)*t)
        }
    }
    if(previous!=null && bestAlong<previous.distanceAlongMeters) {
        return routeProgressAtDistance(route,previous.distanceAlongMeters).copy(deviationMeters=sqrt(bestDistance))
    }
    return RouteProgress(bestSegment,bestFraction,bestAlong,bestPoint,sqrt(bestDistance))
}

fun routeBearingAtDistance(route:List<Pair<Double,Double>>,distanceMeters:Double,fallback:Float=0f):Float {
    if(route.size<2) return fallback
    return routeBearing(route,routeProgressAtDistance(route,distanceMeters).segmentIndex,fallback)
}

/**
 * Camera/arrow heading that anticipates bends using a speed-adaptive window along
 * the route. Circular averaging avoids wrap-around jumps at north (359° -> 1°).
 */
fun adaptiveRouteBearing(
    route:List<Pair<Double,Double>>,
    distanceMeters:Double,
    speedMetersPerSecond:Float,
    fallback:Float=0f
):Float {
    if(route.size<2) return fallback
    val speed=speedMetersPerSecond.coerceIn(0f,45f).toDouble()
    val behind=(2.0+speed*0.18).coerceIn(2.0,8.0)
    val ahead=(5.0+speed*0.72).coerceIn(5.0,22.0)
    val samples=listOf(
        (distanceMeters-behind) to 0.6,
        (distanceMeters-behind*0.45) to 1.0,
        distanceMeters to 2.0,
        (distanceMeters+ahead*0.25) to 2.0,
        (distanceMeters+ahead*0.62) to 1.2,
        (distanceMeters+ahead) to 0.6
    )
    var x=0.0
    var y=0.0
    for((sampleDistance,weight) in samples) {
        val angle=Math.toRadians(routeBearingAtDistance(route,sampleDistance,fallback).toDouble())
        x+=kotlin.math.sin(angle)*weight
        y+=kotlin.math.cos(angle)*weight
    }
    if(kotlin.math.hypot(x,y)<1e-8) return routeBearingAtDistance(route,distanceMeters,fallback)
    return ((Math.toDegrees(kotlin.math.atan2(x,y))+360.0)%360.0).toFloat()
}

/** Short, speed-aware camera response; large turns get more damping, never a snap. */
fun adaptiveHeadingTransitionMillis(speedMetersPerSecond:Float,angleDeltaDegrees:Float):Int {
    val speed=speedMetersPerSecond.coerceIn(0f,45f)
    val base=460f-speed*4.0f
    val turnDamping=(angleDeltaDegrees.coerceIn(0f,180f)*0.85f)
    return (base+turnDamping).toInt().coerceIn(280,650)
}

fun remainingRouteMeters(route:RoutePlan,progressMeters:Double):Double =
    (routeLengthMeters(route.coordinates)-progressMeters).coerceAtLeast(0.0)

fun isForwardDeparture(routeBearing:Float,deviceBearing:Float):Boolean =
    abs(((routeBearing-deviceBearing+540f)%360f)-180f)<145f

object RiyadhRouter {
    private val client=OkHttpClient.Builder().connectTimeout(12,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS).callTimeout(35,TimeUnit.SECONDS).build()

    private data class Candidate(val coordinates:List<Pair<Double,Double>>,val distance:Double,val duration:Double,val json:JSONObject)

    private fun bearingBetween(a:Pair<Double,Double>,b:Pair<Double,Double>):Float {
        val lat1=Math.toRadians(a.first);val lat2=Math.toRadians(b.first)
        val dLon=Math.toRadians(b.second-a.second)
        val y=sin(dLon)*cos(lat2)
        val x=cos(lat1)*sin(lat2)-sin(lat1)*cos(lat2)*cos(dLon)
        return ((Math.toDegrees(atan2(y,x))+360.0)%360.0).toFloat()
    }

    private fun angleDifference(a:Float,b:Float):Float = abs(((a-b+540f)%360f)-180f)

    private fun parseCandidates(root:JSONObject):List<Candidate> {
        val routes=root.optJSONArray("routes") ?: return emptyList()
        return (0 until routes.length()).mapNotNull { index ->
            val item=routes.optJSONObject(index) ?: return@mapNotNull null
            val coords=item.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
            if(coords.length()<2) return@mapNotNull null
            val points=ArrayList<Pair<Double,Double>>(coords.length())
            for(i in 0 until coords.length()) {
                val point=coords.optJSONArray(i) ?: continue
                if(point.length()<2) continue
                val lon=point.optDouble(0,Double.NaN);val lat=point.optDouble(1,Double.NaN)
                if(lat.isFinite() && lon.isFinite()) points+=lat to lon
            }
            if(points.size<2) null else Candidate(points,item.optDouble("distance",Double.MAX_VALUE),item.optDouble("duration",Double.MAX_VALUE),item)
        }
    }

    private suspend fun fetchCandidates(fromLat:Double,fromLon:Double,toLat:Double,toLon:Double,startBearing:Float?,constrained:Boolean):List<Candidate> = withContext(Dispatchers.IO) {
        val bearingQuery=if(constrained) startBearing?.takeIf { it.isFinite() }?.let { "&bearings=${((it.toInt()%360)+360)%360},75;" } ?: "" else ""
        val url="https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&alternatives=3&continue_straight=false${bearingQuery}"
        val request=Request.Builder().url(url).header("User-Agent","Hamed-AI-Delivery/0.3").build()
        client.newCall(request).execute().use { response ->
            if(!response.isSuccessful) emptyList()
            else parseCandidates(JSONObject(response.body?.string() ?: "{}"))
        }
    }

    suspend fun route(fromLat:Double,fromLon:Double,toLat:Double,toLon:Double,english:Boolean=false,startBearing:Float?=null):RoutePlan=withContext(Dispatchers.IO) {
        // First request respects a reliable forward heading. If that over-constrains a junction,
        // retry without a bearing so the router can discover a different legal road approach.
        var candidates=fetchCandidates(fromLat,fromLon,toLat,toLon,startBearing,true)
        fun forward(items:List<Candidate>):List<Candidate> = items.filter { candidate ->
            if(startBearing==null || candidate.coordinates.size<2) true
            else isForwardDeparture(bearingBetween(candidate.coordinates[0],candidate.coordinates[1]),startBearing)
        }
        var usable=forward(candidates)
        if(usable.isEmpty()) {
            candidates=fetchCandidates(fromLat,fromLon,toLat,toLon,null,false)
            usable=forward(candidates)
        }
        if(usable.isEmpty()) error("تعذر العثور على مسار أمامي صالح؛ حاول تحديث الموقع أو إعادة المحاولة")
        val ranked=usable.sortedBy { it.duration }
        val chosen=ranked.first()
        val alternatives=ranked.drop(1).take(3).map { RouteAlternative(it.coordinates,it.distance,it.duration) }
        val instructions=mutableListOf<RouteInstruction>()
        val steps=chosen.json.optJSONArray("legs")?.optJSONObject(0)?.optJSONArray("steps")
        if(steps!=null) for(i in 0 until steps.length()) {
            val step=steps.getJSONObject(i)
            val maneuver=step.optJSONObject("maneuver") ?: continue
            val location=maneuver.optJSONArray("location") ?: continue
            val lon=location.optDouble(0);val lat=location.optDouble(1)
            val road=step.optString("name").takeIf { it.isNotBlank() }
            val type=maneuver.optString("type")
            val modifier=maneuver.optString("modifier")
            val phrase=if(english) when(type) {
                "depart" -> "Head out"; "arrive" -> "You have arrived"
                "turn" -> when(modifier) { "left","sharp left","slight left" -> "Turn left"; "right","sharp right","slight right" -> "Turn right"; "uturn" -> "Make a U-turn"; else -> "Change direction" }
                "roundabout","rotary" -> "Enter the roundabout"; "merge" -> "Merge onto the road"
                "fork" -> if(modifier.contains("left")) "Keep left at the fork" else "Keep right at the fork"
                "on ramp" -> "Take the ramp"; "off ramp" -> "Take the exit ramp"
                "end of road" -> if(modifier.contains("left")) "Turn left at the end of the road" else "Turn right at the end of the road"
                "new name","continue" -> "Continue straight"; else -> "Continue straight"
            } else when(type) {
                "depart" -> "ابدأ السير"; "arrive" -> "وصلت إلى وجهتك"
                "turn" -> when(modifier) { "left","sharp left","slight left" -> "انعطف يساراً"; "right","sharp right","slight right" -> "انعطف يميناً"; "uturn" -> "استدر للخلف"; else -> "غيّر اتجاهك" }
                "roundabout","rotary" -> "ادخل الدوار"; "merge" -> "اندمج مع الطريق"
                "fork" -> if(modifier.contains("left")) "التزم بالفرع الأيسر" else "التزم بالفرع الأيمن"
                "on ramp" -> "اسلك المنحدر"; "off ramp" -> "اخرج من المنحدر"
                "end of road" -> if(modifier.contains("left")) "عند نهاية الطريق انعطف يساراً" else "عند نهاية الطريق انعطف يميناً"
                "new name","continue" -> "واصل السير"; else -> "واصل السير"
            }
            val text=if(road!=null && type!="arrive") phrase+" "+(if(english) "toward " else "باتجاه ")+road else phrase
            instructions += RouteInstruction(text,lat,lon,nearestRouteIndex(chosen.coordinates,lat,lon))
        }
        RoutePlan(chosen.coordinates,chosen.distance,chosen.duration,instructions,alternatives)
    }
}

fun nearestRoutePoint(route:List<Pair<Double,Double>>,lat:Double,lon:Double,previousIndex:Int=0):Pair<Double,Double> {
    if(route.isEmpty()) return lat to lon
    if(route.size==1) return route.first()
    val start=(previousIndex-2).coerceIn(0,route.lastIndex-1)
    val end=(previousIndex+100).coerceIn(start+1,route.lastIndex)
    val mLat=111320.0;val mLon=111320.0*cos(Math.toRadians(lat)).coerceAtLeast(0.01)
    var best=Double.MAX_VALUE;var snapped=route[start]
    for(i in start until end) {
        val a=route[i];val b=route[i+1]
        val ax=(a.second-lon)*mLon;val ay=(a.first-lat)*mLat
        val bx=(b.second-lon)*mLon;val by=(b.first-lat)*mLat
        val dx=bx-ax;val dy=by-ay;val denom=dx*dx+dy*dy
        val t=if(denom<0.001) 0.0 else (-(ax*dx+ay*dy)/denom).coerceIn(0.0,1.0)
        val d=(ax+t*dx)*(ax+t*dx)+(ay+t*dy)*(ay+t*dy)
        if(d<best) { best=d;snapped=(a.first+(b.first-a.first)*t) to (a.second+(b.second-a.second)*t) }
    }
    return snapped
}

fun nearestRouteDistance(route:List<Pair<Double,Double>>,lat:Double,lon:Double):Double {
    if(route.isEmpty()) return Double.MAX_VALUE
    if(route.size==1) return ClusterEngine.distance(lat,lon,route[0].first,route[0].second)
    val metersPerLat=111320.0
    val metersPerLon=111320.0*cos(Math.toRadians(lat)).coerceAtLeast(0.01)
    var best=Double.MAX_VALUE
    for(i in 0 until route.lastIndex) {
        val a=route[i]; val b=route[i+1]
        val ax=(a.second-lon)*metersPerLon; val ay=(a.first-lat)*metersPerLat
        val bx=(b.second-lon)*metersPerLon; val by=(b.first-lat)*metersPerLat
        val dx=bx-ax; val dy=by-ay; val denom=dx*dx+dy*dy
        val t=if(denom<0.001) 0.0 else (-(ax*dx+ay*dy)/denom).coerceIn(0.0,1.0)
        val px=ax+t*dx; val py=ay+t*dy
        best=min(best,sqrt(px*px+py*py))
    }
    return best
}

fun routeBearing(route:List<Pair<Double,Double>>,index:Int,fallback:Float=0f):Float {
    if(route.size<2) return fallback
    val i=index.coerceIn(0,route.lastIndex-1)
    val a=route[i]; val b=route[i+1]
    val lat1=Math.toRadians(a.first); val lat2=Math.toRadians(b.first)
    val dLon=Math.toRadians(b.second-a.second)
    val y=sin(dLon)*cos(lat2)
    val x=cos(lat1)*sin(lat2)-sin(lat1)*cos(lat2)*cos(dLon)
    return ((Math.toDegrees(atan2(y,x))+360.0)%360.0).toFloat()
}

fun nearestRouteIndex(route:List<Pair<Double,Double>>,lat:Double,lon:Double,previousIndex:Int=0):Int {
    if(route.size<2) return 0
    val start=(previousIndex-2).coerceIn(0,route.lastIndex-1)
    val end=(previousIndex+100).coerceIn(start+1,route.lastIndex)
    val metersPerLat=111320.0
    val metersPerLon=111320.0*cos(Math.toRadians(lat)).coerceAtLeast(0.01)
    var bestIndex=start
    var bestDistance=Double.MAX_VALUE
    for(i in start until end) {
        val a=route[i];val b=route[i+1]
        val ax=(a.second-lon)*metersPerLon;val ay=(a.first-lat)*metersPerLat
        val bx=(b.second-lon)*metersPerLon;val by=(b.first-lat)*metersPerLat
        val dx=bx-ax;val dy=by-ay;val denom=dx*dx+dy*dy
        val t=if(denom<0.001) 0.0 else (-(ax*dx+ay*dy)/denom).coerceIn(0.0,1.0)
        val px=ax+t*dx;val py=ay+t*dy
        val distance=px*px+py*py
        if(distance<bestDistance) {
            bestDistance=distance
            bestIndex=if(t>=0.5) i+1 else i
        }
    }
    return bestIndex.coerceAtLeast((previousIndex-2).coerceAtLeast(0))
}

object SharedDestinationResolver {
    private val client=OkHttpClient.Builder().followRedirects(true).followSslRedirects(true)
        .connectTimeout(12,TimeUnit.SECONDS).readTimeout(18,TimeUnit.SECONDS).callTimeout(25,TimeUnit.SECONDS).build()

    suspend fun resolve(raw:String):Pair<Double,Double>?=withContext(Dispatchers.IO) {
        val initial=raw.trim()
        val uri=runCatching { Uri.parse(initial) }.getOrNull()
        fun parseCoordinates(text:String):Pair<Double,Double>? {
            val patterns=listOf(
                Regex("!3d(-?\\d{1,2}\\.\\d+)!4d(-?\\d{1,3}\\.\\d+)",RegexOption.IGNORE_CASE),
                Regex("@(-?\\d{1,2}\\.\\d+),\\s*(-?\\d{1,3}\\.\\d+)"),
                Regex("(?:latitude|lat)\\\"?\\s*[:=]\\s*(-?\\d{1,2}\\.\\d+)[\\s\\S]{0,140}?(?:longitude|lng|lon)\\\"?\\s*[:=]\\s*(-?\\d{1,3}\\.\\d+)",RegexOption.IGNORE_CASE),
                Regex("(-?\\d{1,2}\\.\\d+)\\s*,\\s*(-?\\d{1,3}\\.\\d+)")
            )
            for(pattern in patterns) {
                val match=pattern.find(text) ?: continue
                val lat=match.groupValues[1].toDoubleOrNull() ?: continue
                val lon=match.groupValues[2].toDoubleOrNull() ?: continue
                if(lat in -90.0..90.0 && lon in -180.0..180.0) return lat to lon
            }
            return null
        }
        parseCoordinates(initial)?.let { return@withContext it }
        val keys=listOf("q","query","destination","daddr","ll","center","latlng","address","delivery_address","dropoff","location")
        for(key in keys) uri?.getQueryParameter(key)?.let { parseCoordinates(it)?.let { point -> return@withContext point } }
        val directLat=uri?.getQueryParameter("lat")?.toDoubleOrNull() ?: uri?.getQueryParameter("latitude")?.toDoubleOrNull()
        val directLon=uri?.getQueryParameter("lng")?.toDoubleOrNull() ?: uri?.getQueryParameter("lon")?.toDoubleOrNull() ?: uri?.getQueryParameter("longitude")?.toDoubleOrNull()
        if(directLat!=null && directLon!=null && directLat in -90.0..90.0 && directLon in -180.0..180.0) return@withContext directLat to directLon
        val resolved=runCatching {
            val request=Request.Builder().url(initial).header("User-Agent","Hamed-AI-Delivery/0.3 Android").build()
            client.newCall(request).execute().use { response ->
                response.request.url.toString()+"\n"+response.body?.string().orEmpty().take(1_500_000)
            }
        }.getOrNull().orEmpty()
        parseCoordinates(resolved)?.let { return@withContext it }
        val address=keys.firstNotNullOfOrNull { key -> uri?.getQueryParameter(key)?.takeIf { it.length>4 } }
            ?: Regex("(?:address|location|destination)[=:]([^&]+)",RegexOption.IGNORE_CASE).find(resolved)?.groupValues?.get(1)
        if(address.isNullOrBlank()) return@withContext null
        val geoUri=Uri.parse("https://nominatim.openstreetmap.org/search").buildUpon()
            .appendQueryParameter("q",address).appendQueryParameter("format","json").appendQueryParameter("limit","1")
            .build()
        runCatching {
            val request=Request.Builder().url(geoUri.toString()).header("User-Agent","Hamed-AI-Delivery/0.3 (courier navigation)").build()
            client.newCall(request).execute().use { response ->
                val item=org.json.JSONArray(response.body?.string().orEmpty()).optJSONObject(0) ?: return@use null
                val lat=item.optString("lat").toDoubleOrNull() ?: return@use null
                val lon=item.optString("lon").toDoubleOrNull() ?: return@use null
                if(lat in 24.0..25.5 && lon in 45.8..47.8) lat to lon else null
            }
        }.getOrNull()
    }
}

fun remainingRouteMeters(route:RoutePlan,index:Int):Double {
    if(route.coordinates.size<2) return 0.0
    val start=index.coerceIn(0,route.coordinates.lastIndex)
    var total=0.0
    for(i in start until route.coordinates.lastIndex) {
        val a=route.coordinates[i]; val b=route.coordinates[i+1]
        total+=ClusterEngine.distance(a.first,a.second,b.first,b.second)
    }
    return total
}
fun formatDistance(meters:Double):String=if(meters>=1000)String.format(java.util.Locale.US,"%.1f كم",meters/1000) else "${meters.toInt()} م"
fun formatDuration(seconds:Double):String {val mins=(seconds/60).roundToInt();return if(mins<60)"$mins د" else "${mins/60} س ${mins%60} د"}
