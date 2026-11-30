package com.hamed.aidelivery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking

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
    @Test fun neighborhoodNameIsAttachedToCluster() {
        val places = listOf(
            FoodPlace("1","A",24.71360,46.67530,"restaurant"),
            FoodPlace("2","B",24.71380,46.67545,"fast_food")
        )
        val area = RiyadhNeighborhood("n1","حي العليا",24.7137,46.6754,"suburb")
        val clusters = ClusterEngine.build(places,24.7136,46.6753,emptySet(),listOf(area))
        assertEquals("حي العليا",clusters.first().label)
    }

    @Test fun verifiedTakeawayTagImprovesClusterScore() {
        val ordinary = listOf(
            FoodPlace("a1","A",24.7136,46.6753,"restaurant"),
            FoodPlace("a2","B",24.7137,46.6754,"restaurant")
        )
        val courierReady = listOf(
            FoodPlace("b1","C",24.7136,46.6753,"restaurant",takeawayCapable=true),
            FoodPlace("b2","D",24.7137,46.6754,"restaurant",deliveryCapable=true)
        )
        val ordinaryScore=ClusterEngine.build(ordinary,24.7136,46.6753,emptySet()).first().score
        val readyScore=ClusterEngine.build(courierReady,24.7136,46.6753,emptySet()).first().score
        assertTrue(readyScore>ordinaryScore)
    }

    @Test fun fiveMinuteWaitTriggersOnlyWhenNoOrderIsActive() {
        val arrival=1_000_000L
        assertTrue(!CourierRules.waitExpired(arrival,arrival+CourierRules.WAIT_WITHOUT_ORDER_MS-1,false))
        assertTrue(CourierRules.waitExpired(arrival,arrival+CourierRules.WAIT_WITHOUT_ORDER_MS,false))
        assertTrue(!CourierRules.waitExpired(arrival,arrival+CourierRules.WAIT_WITHOUT_ORDER_MS,true))
    }

    @Test fun automaticAndManualExclusionsUseDifferentDurations() {
        val now=10_000L
        assertEquals(now+15*60*1000L,CourierRules.exclusionUntil(now,false))
        assertEquals(now+10*60*1000L,CourierRules.exclusionUntil(now,true))
    }

    @Test fun arrivalRadiusHasHysteresisToPreventTimerFlicker() {
        assertTrue(120.0<CourierRules.ARRIVAL_RESET_RADIUS_METERS)
        assertTrue(CourierRules.ARRIVAL_RESET_RADIUS_METERS>CourierRules.ARRIVAL_RADIUS_METERS)
    }

    @Test fun nearbyUsefulHotspotCanOutrankFartherDenseHotspot() {
        val nearby=CourierRules.hotspotScore(6,80.0,300.0)
        val far=CourierRules.hotspotScore(50,600.0,8000.0)
        assertTrue(nearby>far)
    }

    @Test fun denserCompactHotspotWinsAtEqualDistance() {
        val dense=CourierRules.hotspotScore(30,80.0,800.0)
        val sparse=CourierRules.hotspotScore(4,80.0,800.0)
        assertTrue(dense>sparse)
    }

    @Test fun arrivalRadiusExpandsForLargeRestaurantHotspots() {
        assertEquals(120.0,CourierRules.arrivalRadiusMeters(80.0),0.01)
        assertTrue(CourierRules.arrivalRadiusMeters(600.0)>CourierRules.arrivalRadiusMeters(80.0))
        assertTrue(CourierRules.arrivalRadiusMeters(900.0)<=350.0)
        assertTrue(CourierRules.resetRadiusMeters(600.0)>CourierRules.arrivalRadiusMeters(600.0))
    }

    @Test fun routeDeviationUsesDistanceToRoadSegmentNotOnlySparseVertices() {
        val route=listOf(24.0 to 46.0,24.02 to 46.0)
        val onRoad=nearestRouteDistance(route,24.01,46.0001)
        val offRoad=nearestRouteDistance(route,24.01,46.002)
        assertTrue(onRoad<15.0)
        assertTrue(offRoad>150.0)
    }

    @Test fun offRouteRecoveryTriggersEarlierWithReliableGpsFixes() {
        assertTrue(!OffRouteRules.shouldReroute(30.0,20.0,1,10_000L))
        assertTrue(OffRouteRules.shouldReroute(30.0,20.0,2,10_000L))
        assertTrue(OffRouteRules.shouldReroute(70.0,20.0,1,10_000L))
        assertTrue(!OffRouteRules.shouldReroute(70.0,30.0,1,10_000L))
        assertTrue(!OffRouteRules.shouldReroute(70.0,20.0,1,2_000L))
        assertTrue(!OffRouteRules.shouldReroute(70.0,40.0,2,10_000L))
    }

    @Test fun forwardRouteClassifierAllowsSmallHeadingDifferenceAndRejectsReverseDeparture() {
        assertTrue(isForwardDeparture(5f,355f))
        assertTrue(isForwardDeparture(90f,20f))
        assertTrue(!isForwardDeparture(180f,0f))
    }

    @Test fun routeBearingPointsAlongTheNextRoadSegment() {
        val east=listOf(24.0 to 46.0,24.0 to 46.01)
        val bearing=routeBearing(east,0)
        assertTrue(bearing in 80f..100f)
    }

    @Test fun sharedMapLinkCoordinatesAreExtractedWithoutOpeningAnotherMapApp() = runBlocking {
        val point=SharedDestinationResolver.resolve("https://maps.google.com/@24.7136,46.6753,15z")
        assertEquals(24.7136,point?.first ?: 0.0,0.00001)
        assertEquals(46.6753,point?.second ?: 0.0,0.00001)
    }

    @Test fun routeMarkerProjectionSnapsExactlyToThePolyline() {
        val route=listOf(24.0 to 46.0,24.01 to 46.0,24.02 to 46.0)
        val point=nearestRoutePoint(route,24.008,46.001,0)
        assertEquals(24.008,point.first,0.000001)
        assertEquals(46.0,point.second,0.000001)
    }

    @Test fun routeMatchingUsesSegmentProjectionAndKeepsForwardProgress() {
        val route=listOf(24.0 to 46.0,24.01 to 46.0,24.02 to 46.0,24.03 to 46.0)
        val onSegment=nearestRouteIndex(route,24.015,46.0001,1)
        assertTrue(onSegment in 1..2)
        val afterNoise=nearestRouteIndex(route,24.009,46.0001,2)
        assertTrue(afterNoise>=0)
    }

    @Test fun routeMatchingDoesNotJumpToDistantLaterLoopSegment() {
        val route=listOf(
            24.0 to 46.0,24.001 to 46.0,24.002 to 46.0,
            24.002 to 46.001,24.001 to 46.001,24.0 to 46.001
        )
        val index=nearestRouteIndex(route,24.001,46.0001,1)
        assertTrue(index in 0..3)
    }

    @Test fun routeProgressMovesForwardAndNeverBacktracksOnGpsNoise() {
        val route=listOf(24.0 to 46.0,24.001 to 46.0,24.002 to 46.0,24.003 to 46.0)
        val first=matchForwardRouteProgress(route,24.0015,46.00002)
        val noisyBehind=matchForwardRouteProgress(route,24.0011,46.00002,first)
        assertTrue(noisyBehind.distanceAlongMeters>=first.distanceAlongMeters)
        assertEquals(first.distanceAlongMeters,noisyBehind.distanceAlongMeters,0.01)
    }

    @Test fun completedRouteKeepsEveryRoadVertexAndDoesNotCutAcrossBends() {
        val route=listOf(
            24.0 to 46.0,
            24.001 to 46.0,
            24.001 to 46.001,
            24.002 to 46.001
        )
        val beforeLastSegment=ClusterEngine.distance(route[0].first,route[0].second,route[1].first,route[1].second)+
            ClusterEngine.distance(route[1].first,route[1].second,route[2].first,route[2].second)
        val lastSegment=ClusterEngine.distance(route[2].first,route[2].second,route[3].first,route[3].second)
        val progressDistance=beforeLastSegment+lastSegment*0.4
        val (completed,remaining)=splitRouteGeometryAtDistance(route,progressDistance)
        val expectedPivot=routeProgressAtDistance(route,progressDistance).point

        assertEquals(route.take(3),completed.take(3))
        assertEquals(expectedPivot,completed.last())
        assertEquals(expectedPivot,remaining.first())
        assertEquals(route.drop(3),remaining.drop(1))
        assertTrue(nearestRouteDistance(completed,expectedPivot.first,expectedPivot.second)<0.1)
    }

    @Test fun routeColourAndArrowCanShareOneExactPolylinePosition() {
        val route=listOf(24.0 to 46.0,24.001 to 46.0,24.002 to 46.001)
        val total=routeLengthMeters(route)
        val halfway=routeProgressAtDistance(route,total*0.5)
        assertTrue(halfway.segmentIndex in 0..1)
        assertTrue(halfway.fraction in 0.0..1.0)
        assertEquals(total*0.5,halfway.distanceAlongMeters,0.01)
        assertTrue(remainingRouteMeters(RoutePlan(route,total,60.0),halfway.distanceAlongMeters)<total)
    }

    @Test fun routeBearingDoesNotSwitchBeforeArrowReachesTheTurn() {
        val route=listOf(24.0 to 46.0,24.001 to 46.0,24.001 to 46.001)
        val beforeTurn=routeBearingAtDistance(route,routeLengthMeters(route)*0.45)
        val afterTurn=routeBearingAtDistance(route,routeLengthMeters(route)*0.80)
        assertTrue(beforeTurn in 0f..20f)
        assertTrue(afterTurn in 80f..100f)
    }

    @Test fun adaptiveCameraHeadingEasesIntoAndOutOfARouteTurn() {
        val route=listOf(
            24.0 to 46.0,
            24.001 to 46.0,
            24.001 to 46.001
        )
        val turnDistance=ClusterEngine.distance(route[0].first,route[0].second,route[1].first,route[1].second)
        val before=adaptiveRouteBearing(route,turnDistance-8.0,8f)
        val around=adaptiveRouteBearing(route,turnDistance+1.0,8f)
        val after=adaptiveRouteBearing(route,turnDistance+18.0,8f)
        assertTrue(before in 0f..75f)
        assertTrue(around in 0f..90f)
        assertTrue(after in 10f..100f)
        assertTrue(around>=before)
        assertTrue(after>=around)
    }

    @Test fun adaptiveCameraHeadingHandlesNorthWrapAndBoundsTurnSpeed() {
        val route=listOf(
            24.0 to 46.0,
            24.001 to 46.00001,
            24.002 to 46.0
        )
        val heading=adaptiveRouteBearing(route,routeLengthMeters(route)*0.5,12f)
        assertTrue(heading.isFinite() && heading in 0f..360f)
        assertTrue(adaptiveHeadingTransitionMillis(0f,180f) in 280..650)
        assertTrue(adaptiveHeadingTransitionMillis(35f,15f) in 280..650)
    }

    @Test fun compassHeadingWrapsAcrossNorthWithoutLargeReverseTurn() {
        assertEquals(20f,shortestHeadingDelta(350f,10f),0.001f)
        assertEquals(-20f,shortestHeadingDelta(10f,350f),0.001f)
    }

    @Test fun routeMotionPathPrecomputesAndInterpolatesTheRoadPolyline() {
        val route=listOf(24.0 to 46.0,24.001 to 46.0,24.001 to 46.001)
        val path=RouteMotionPath(route)
        val half=path.progressAtDistance(path.lengthMeters*0.5)
        assertTrue(path.lengthMeters>200.0)
        assertTrue(half.segmentIndex in 0..1)
        assertTrue(half.fraction in 0.0..1.0)
        val (done,left)=path.splitAtDistance(half.distanceAlongMeters)
        assertEquals(half.point,done.last())
        assertEquals(half.point,left.first())
    }

    @Test fun continuousMotionRetargetingNeverTeleportsAtGpsFix() {
        val motion=ContinuousNavigationMotion()
        motion.reset(0.0,10f,350f,1_000L)
        val before=motion.frame(1_700L)
        motion.updateFix(8.0,10f,10f,1_700L)
        val atFix=motion.frame(1_700L)
        assertEquals(before.distanceAlongMeters,atFix.distanceAlongMeters,0.001)
        assertEquals(before.heading,atFix.heading,0.001f)
        val quarter=motion.frame(1_950L)
        assertTrue(quarter.distanceAlongMeters>atFix.distanceAlongMeters)
        assertTrue(quarter.distanceAlongMeters<atFix.distanceAlongMeters+5.0)
        assertTrue(quarter.heading in 350f..360f || quarter.heading in 0f..10f)
        val settled=motion.frame(2_400L)
        assertTrue(settled.distanceAlongMeters>quarter.distanceAlongMeters)
        assertTrue(settled.heading in 0f..20f)
    }

    @Test fun continuousMotionHandlesGpsCorrectionWithoutBreakingForwardMotion() {
        val motion=ContinuousNavigationMotion()
        motion.reset(100.0,7f,90f,10_000L)
        val first=motion.frame(10_400L)
        motion.updateFix(first.distanceAlongMeters-2.0,7f,92f,10_400L)
        val atCorrection=motion.frame(10_400L)
        val later=motion.frame(10_700L)
        assertEquals(first.distanceAlongMeters,atCorrection.distanceAlongMeters,0.001)
        assertTrue(later.distanceAlongMeters>atCorrection.distanceAlongMeters)
        assertTrue(later.distanceAlongMeters<atCorrection.distanceAlongMeters+4.0)
    }

    @Test fun gpsMotionFilterUsesFreshCompassWhenNearlyStationary() {
        val filter=GpsMotionFilter()
        filter.update(24.7136,46.6753,5f,1_000L,0f,0f)!!
        filter.setCompassHeading(10f,1_500L)
        val next=filter.update(24.7136,46.6753,5f,1_700L,0f,0f)!!
        assertTrue(next.bearing>0f && next.bearing<30f)
    }

    @Test fun gpsMotionFilterKeepsPositionContinuous() {
        val filter=GpsMotionFilter()
        val a=filter.update(24.7136,46.6753,8f,1_000L,90f,8f)!!
        val b=filter.update(24.71361,46.6755,8f,1_700L,90f,8f)!!
        assertTrue(ClusterEngine.distance(a.latitude,a.longitude,b.latitude,b.longitude)<40.0)
        assertTrue(b.speed>=0f)
    }

    @Test fun gpsMotionFilterIgnoresSmallStationaryGpsWander() {
        val filter=GpsMotionFilter()
        val first=filter.update(24.7136,46.6753,8f,1_000L,90f,0f)!!
        val noisy=filter.update(24.7136,46.67532,8f,1_700L,90f,0f)!!
        assertTrue(ClusterEngine.distance(first.latitude,first.longitude,noisy.latitude,noisy.longitude)<1.0)
    }

    @Test fun routeProgressSuppressesGpsNoiseAndCapsSuddenForwardBursts() {
        val route=listOf(24.0 to 46.0,24.01 to 46.0)
        val previous=routeProgressAtDistance(route,10.0).copy(timeMillis=1_000L)
        val tinyNoise=routeProgressAtDistance(route,11.0)
        val held=stabilizeForwardRouteProgress(route,previous,tinyNoise,5f,20f,1_700L)
        assertEquals(previous.distanceAlongMeters,held.distanceAlongMeters,0.001)

        val farAhead=routeProgressAtDistance(route,80.0)
        val bounded=stabilizeForwardRouteProgress(route,previous,farAhead,5f,20f,1_700L)
        assertTrue(bounded.distanceAlongMeters>previous.distanceAlongMeters)
        assertTrue(bounded.distanceAlongMeters-previous.distanceAlongMeters<=18.0)
    }

    @Test fun gpsMotionFilterRejectsLargeSingleFixJump() {
        val filter=GpsMotionFilter()
        val a=filter.update(24.7136,46.6753,6f,1_000L)!!
        val b=filter.update(24.75,46.72,6f,1_800L)!!
        assertEquals(a.latitude,b.latitude,0.0000001)
        assertEquals(a.longitude,b.longitude,0.0000001)
    }

    @Test fun predictionConnectorAndManeuverWindowAreBounded() {
        assertEquals(102.0,predictedRouteDisplayDistance(100.0,8f),0.001)
        assertEquals(122.5,predictedRouteDisplayDistance(100.0,45f,2.0),0.001)
        val end=24.7136 to 46.6753; val dest=24.7140 to 46.6753
        assertEquals(2,buildDestinationApproachConnector(end,dest)?.size ?: 0)
        assertTrue(buildDestinationApproachConnector(end,24.72 to 46.69)==null)
        val points=listOf(24.0 to 46.0,24.001 to 46.0,24.002 to 46.0,24.003 to 46.0)
        val r=RoutePlan(points,routeLengthMeters(points),60.0,listOf(RouteInstruction("1",24.001,46.0,1),RouteInstruction("2",24.002,46.0,2),RouteInstruction("3",24.003,46.0,3)))
        assertTrue(upcomingRouteManeuvers(r,routeLengthMeters(points)*.40,180.0).none{it.text=="1"})
        assertTrue(upcomingRouteManeuvers(r,routeLengthMeters(points)*.40,180.0).any{it.text=="2"})
    }

    @Test fun themePreferenceSupportsAutomaticAndManualModes() {
        assertTrue(resolveDarkTheme("auto",5))
        assertTrue(!resolveDarkTheme("auto",12))
        assertTrue(resolveDarkTheme("dark",12))
        assertTrue(!resolveDarkTheme("light",23))
    }
    @Test fun voiceLeadDistanceAdaptsToSpeedAndUsesRouteGeometry() {
        assertEquals(35.0,maneuverVoiceLeadMeters(0f),0.001)
        assertEquals(80.0,maneuverVoiceLeadMeters(10f),0.001)
        assertEquals(180.0,maneuverVoiceLeadMeters(45f),0.001)
        val points=listOf(24.0 to 46.0,24.001 to 46.0,24.001 to 46.001)
        val route=RoutePlan(points,routeLengthMeters(points),60.0,listOf(RouteInstruction("turn",24.001,46.001,2)))
        val distance=routeDistanceToInstruction(route,50.0,route.instructions.first())
        assertTrue(distance!=null)
        assertTrue(distance!!>150.0)
        assertTrue(routeDistanceToInstruction(route,0.0,RouteInstruction("bad",0.0,0.0,99))==null)
    }

}
