package com.hamed.aidelivery

import android.content.Context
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

data class FoodPlace(val id:String,val name:String,val latitude:Double,val longitude:Double,val kind:String,val cuisine:String="",val openingHours:String="",val deliveryCapable:Boolean=false,val takeawayCapable:Boolean=false)
data class RiyadhNeighborhood(val id:String,val name:String,val latitude:Double,val longitude:Double,val kind:String)
data class RestaurantCluster(val id:String,val latitude:Double,val longitude:Double,val places:List<FoodPlace>,val score:Double,val neighborhood:String="") {
    val count:Int get()=places.size
    val label:String get()=neighborhood.ifBlank { places.firstOrNull()?.name?.let { "$it + ${count-1}" } ?: "تجمع مطاعم" }
}
data class RouteInstruction(val text:String,val latitude:Double,val longitude:Double,val atRouteIndex:Int)
data class RoutePlan(val coordinates: List<Pair<Double, Double>>,val distanceMeters: Double,val durationSeconds: Double,val instructions:List<RouteInstruction> = emptyList())

object DriverDatabase {
    private const val DB_NAME = "hamed_riyadh_places.db"
    @Volatile private var helper: PlacesDb? = null
    fun init(context: Context) { if (helper == null) synchronized(this) { if (helper == null) helper = PlacesDb(context.applicationContext) } }
    fun all():List<FoodPlace> = helper?.all() ?: emptyList()
    fun allNeighborhoods():List<RiyadhNeighborhood> = helper?.allNeighborhoods() ?: emptyList()
    fun replace(items:List<FoodPlace>,areas:List<RiyadhNeighborhood>) { helper?.replace(items,areas) }
    private class PlacesDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, 3) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE places(id TEXT PRIMARY KEY, name TEXT NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL, kind TEXT NOT NULL, cuisine TEXT NOT NULL DEFAULT '', opening_hours TEXT NOT NULL DEFAULT '', delivery INTEGER NOT NULL DEFAULT 0, takeaway INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX places_geo ON places(lat, lon)")
            db.execSQL("CREATE TABLE neighborhoods(id TEXT PRIMARY KEY,name TEXT NOT NULL,lat REAL NOT NULL,lon REAL NOT NULL,kind TEXT NOT NULL)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if(oldVersion<2) {
                db.execSQL("ALTER TABLE places ADD COLUMN cuisine TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE places ADD COLUMN opening_hours TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE places ADD COLUMN delivery INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE places ADD COLUMN takeaway INTEGER NOT NULL DEFAULT 0")
            }
            if(oldVersion<3) db.execSQL("CREATE TABLE IF NOT EXISTS neighborhoods(id TEXT PRIMARY KEY,name TEXT NOT NULL,lat REAL NOT NULL,lon REAL NOT NULL,kind TEXT NOT NULL)")
        }
        fun all(): List<FoodPlace> {
            val result = mutableListOf<FoodPlace>()
            readableDatabase.rawQuery("SELECT id,name,lat,lon,kind,cuisine,opening_hours,delivery,takeaway FROM places", null).use { c ->
                while (c.moveToNext()) result += FoodPlace(c.getString(0),c.getString(1),c.getDouble(2),c.getDouble(3),c.getString(4),c.getString(5),c.getString(6),c.getInt(7)==1,c.getInt(8)==1)
            }
            return result
        }
        fun allNeighborhoods():List<RiyadhNeighborhood> {
            val result=mutableListOf<RiyadhNeighborhood>()
            readableDatabase.rawQuery("SELECT id,name,lat,lon,kind FROM neighborhoods",null).use { c ->
                while(c.moveToNext()) result+=RiyadhNeighborhood(c.getString(0),c.getString(1),c.getDouble(2),c.getDouble(3),c.getString(4))
            }
            return result
        }
        fun replace(items:List<FoodPlace>,areas:List<RiyadhNeighborhood>) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete("places", null, null)
                db.delete("neighborhoods",null,null)
                areas.distinctBy { it.id }.forEach { a ->
                    db.execSQL("INSERT OR REPLACE INTO neighborhoods VALUES(?,?,?,?,?)",arrayOf(a.id,a.name,a.latitude,a.longitude,a.kind))
                }
                val now = System.currentTimeMillis()
                items.forEach { p -> db.execSQL("INSERT OR REPLACE INTO places VALUES(?,?,?,?,?,?,?,?,?,?)", arrayOf(p.id,p.name,p.latitude,p.longitude,p.kind,p.cuisine,p.openingHours,if(p.deliveryCapable)1 else 0,if(p.takeawayCapable)1 else 0,now)) }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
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

object RiyadhRouter {
    private val client=OkHttpClient.Builder().connectTimeout(12,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS).build()
    suspend fun route(fromLat:Double,fromLon:Double,toLat:Double,toLon:Double):RoutePlan=withContext(Dispatchers.IO) {
        val url="https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true"
        val request=Request.Builder().url(url).header("User-Agent","Hamed-AI-Delivery/0.2").build()
        client.newCall(request).execute().use { response ->
            if(!response.isSuccessful) error("تعذر حساب المسار (${response.code})")
            val root=JSONObject(response.body?.string() ?: error("استجابة مسار فارغة"))
            val route=root.optJSONArray("routes")?.optJSONObject(0) ?: error("لم يتم العثور على مسار")
            val coords=route.getJSONObject("geometry").getJSONArray("coordinates")
            val points=ArrayList<Pair<Double,Double>>(coords.length())
            for(i in 0 until coords.length()){val c=coords.getJSONArray(i);points+=c.getDouble(1) to c.getDouble(0)}
            val instructions=mutableListOf<RouteInstruction>()
            val legs=route.optJSONArray("legs")
            val steps=legs?.optJSONObject(0)?.optJSONArray("steps")
            if(steps!=null) for(i in 0 until steps.length()) {
                val step=steps.getJSONObject(i)
                val maneuver=step.optJSONObject("maneuver") ?: continue
                val location=maneuver.optJSONArray("location") ?: continue
                val lon=location.optDouble(0); val lat=location.optDouble(1)
                val road=step.optString("name").takeIf { it.isNotBlank() }
                val type=maneuver.optString("type")
                val modifier=maneuver.optString("modifier")
                val phrase=when(type) {
                    "depart" -> "ابدأ السير"
                    "arrive" -> "وصلت إلى وجهتك"
                    "turn" -> when(modifier) { "left","sharp left","slight left" -> "انعطف يساراً"; "right","sharp right","slight right" -> "انعطف يميناً"; "uturn" -> "استدر للخلف"; else -> "غيّر اتجاهك" }
                    "roundabout","rotary" -> "ادخل الدوار"
                    "merge" -> "اندمج مع الطريق"
                    "fork" -> if(modifier.contains("left")) "التزم بالفرع الأيسر" else "التزم بالفرع الأيمن"
                    "on ramp" -> "اسلك المنحدر"
                    "off ramp" -> "اخرج من المنحدر"
                    "end of road" -> if(modifier.contains("left")) "عند نهاية الطريق انعطف يساراً" else "عند نهاية الطريق انعطف يميناً"
                    "new name","continue" -> "واصل السير"
                    else -> "واصل السير"
                }
                val text=if(road!=null && type!="arrive") "$phrase باتجاه $road" else phrase
                instructions += RouteInstruction(text,lat,lon,nearestRouteIndex(points,lat,lon))
            }
            RoutePlan(points,route.optDouble("distance"),route.optDouble("duration"),instructions)
        }
    }
}

fun nearestRouteDistance(route:List<Pair<Double,Double>>,lat:Double,lon:Double):Double = route.minOfOrNull { ClusterEngine.distance(lat,lon,it.first,it.second) } ?: Double.MAX_VALUE

fun nearestRouteIndex(route:List<Pair<Double,Double>>,lat:Double,lon:Double):Int {
    if(route.isEmpty()) return 0
    var best=0;var bestDistance=Double.MAX_VALUE
    route.forEachIndexed{i,p->val d=ClusterEngine.distance(lat,lon,p.first,p.second);if(d<bestDistance){bestDistance=d;best=i}}
    return best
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
