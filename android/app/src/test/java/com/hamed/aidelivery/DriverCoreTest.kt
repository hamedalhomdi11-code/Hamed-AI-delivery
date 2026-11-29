package com.hamed.aidelivery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriverCoreTest {
    @Test fun distanceIsZeroForSamePoint() {
        assertEquals(0.0, ClusterEngine.distance(24.7136,46.6753,24.7136,46.6753), 0.01)
    }

    @Test fun nearbyRestaurantsFormOneCluster() {
        val places = listOf(
            FoodPlace("1","A",24.71360,46.67530,"restaurant"),
            FoodPlace("2","B",24.71380,46.67545,"fast_food"),
            FoodPlace("3","C",24.71370,46.67555,"cafe")
        )
        val clusters = ClusterEngine.build(places,24.7136,46.6753,emptySet())
        assertEquals(1,clusters.size)
        assertEquals(3,clusters.first().count)
    }

    @Test fun excludedClusterIsNotRecommended() {
        val places = listOf(
            FoodPlace("1","A",24.71360,46.67530,"restaurant"),
            FoodPlace("2","B",24.71380,46.67545,"fast_food")
        )
        val cluster = ClusterEngine.build(places,24.7136,46.6753,emptySet()).first()
        assertTrue(ClusterEngine.build(places,24.7136,46.6753,setOf(cluster.id)).isEmpty())
    }

    @Test fun remainingDistanceShrinksAlongRoute() {
        val route = RoutePlan(listOf(24.0 to 46.0,24.001 to 46.0,24.002 to 46.0),200.0,60.0)
        val full = remainingRouteMeters(route,0)
        val later = remainingRouteMeters(route,1)
        assertTrue(full > later)
        assertTrue(later > 0)
    }

    @Test fun nearestRouteIndexFindsClosestPoint() {
        val route = listOf(24.0 to 46.0,24.01 to 46.01,24.02 to 46.02)
        assertEquals(1,nearestRouteIndex(route,24.0101,46.0101))
    }
}
