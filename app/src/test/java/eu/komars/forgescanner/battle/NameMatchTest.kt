package eu.komars.forgescanner.battle
import org.junit.Assert.*
import org.junit.Test

class NameMatchTest {
 @Test fun ocrSpacingAndConfusableDigitsMatchTheRosterName() {
  assertTrue(NameMatch.same("SmokeyNagata","Smokey Nagata"))
  assertTrue(NameMatch.same("Debro","Debr0"))
  assertTrue(NameMatch.same("HuzarowskyPI","HuzarowskyPL"))
 }
 @Test fun upsideDownNicknameMatchesItsRosterSpelling() {
  assertTrue(NameMatch.same("euepz","zdana"))
  assertFalse(NameMatch.same("euepz","Leadbiz"))
 }
 @Test fun verifiedAvatarCanCorroborateOneGNineConfusion() {
  assertTrue(NameMatch.gNineConfusion("9opl","gopl"))
  assertTrue(NameMatch.gNineConfusion("go9l","gogl"))
  assertFalse(NameMatch.gNineConfusion("9oxl","gopl"))
  assertFalse(NameMatch.gNineConfusion("9op","gop"))
  assertFalse(NameMatch.same("9opl","gopl"))
 }
 @Test fun differentOrShortNamesAreStillRejected() {
  assertFalse(NameMatch.same("JKH","JKG"))
  assertFalse(NameMatch.same("Leadbiz","Tortellini"))
  assertFalse(NameMatch.same("",""))
 }
}
