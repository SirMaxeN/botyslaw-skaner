package eu.komars.forgescanner.ui

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class StartupMotionTest {
 @Test fun hammerMovesWithoutJumpsAndLandsWhenTheSparksStart() {
  for(time in 0L..4500L)assertEquals("at $time",StartupMotion.angle(time),StartupMotion.angle(time+1),1.2f)
  val strike=(0L..1500L).first {StartupMotion.sinceStrike(it)==0f}
  assertEquals((0L..1500L).maxOf(StartupMotion::angle),StartupMotion.angle(strike),.5f)
  assertTrue("The first strike must fit into the shortest time on screen",strike<StartupScreen.MINIMUM_MILLIS/2+100)
 }
 @Test fun hammerFaceMeetsTheGlowingBar() {
  // Middle of the lower right face in the 322×362 picture, turned around the grip at the lowest angle.
  val scale=StartupMotion.HAMMER_HEIGHT/362
  val x=(293-322*StartupMotion.GRIP_X)*scale;val y=(193-362*StartupMotion.GRIP_Y)*scale
  val angle=Math.toRadians((0L..1500L).maxOf(StartupMotion::angle).toDouble())
  assertEquals(StartupMotion.IMPACT_X.toDouble(),StartupMotion.PIVOT_X+x*cos(angle)-y*sin(angle),.03)
  assertEquals(StartupMotion.IMPACT_Y.toDouble(),StartupMotion.PIVOT_Y+x*sin(angle)+y*cos(angle),.03)
 }
}
