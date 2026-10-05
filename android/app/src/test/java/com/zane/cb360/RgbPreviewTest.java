package com.zane.cb360;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;
public class RgbPreviewTest {
 private FusionMath.Rgb rgb(long time) { int[] pixels={0xffff0000,0xff00ff00,0xff0000ff,0xffffffff};return new FusionMath.Rgb(2,2,pixels,time,90,false,true); }
 @Test public void standalonePreviewNeedsFreshCameraButNoThermalTime() {
  RgbPreview.Result image=RgbPreview.render(rgb(1000),90,0,new FusionSettings(),1100);
  assertNotNull(image);assertEquals(360,image.width);assertEquals(480,image.height);
  assertTrue(Arrays.stream(image.pixels).anyMatch(c->c!=RgbPreview.EMPTY_COLOR));
 }
 @Test public void freshnessBoundaryAccepts500RejectsStaleFutureMissing() {
  assertNotNull(RgbPreview.render(rgb(1000),0,0,new FusionSettings(),1500));
  assertNull(RgbPreview.render(rgb(1000),0,0,new FusionSettings(),1501));
  assertNull(RgbPreview.render(rgb(1000),0,0,new FusionSettings(),999));
  assertNull(RgbPreview.render(null,0,0,new FusionSettings(),1000));
 }
 @Test public void allDisplayDirectionsMatchExistingPairedSourceGeometry() {
  FusionMath.Rgb camera=rgb(1000);FusionSettings settings=new FusionSettings().withAlignment(.1f,-.1f,1.2f,90,true);
  for(int display:new int[]{0,90,180,270}) {
   int thermal=(90-display+360)%360;
   RgbPreview.Result actual=RgbPreview.render(camera,thermal,display,settings,1100);
   FusionImage expected=FusionMath.rgbReference(thermal,display,1000,camera,settings,1100);
   assertEquals(expected.width,actual.width);assertEquals(expected.height,actual.height);
   assertArrayEquals("display "+display,expected.pixels,actual.pixels);
  }
 }
 @Test public void missingPairDoesNotRelaxCompositionGuard() {
  FusionMath.Rgb camera=rgb(1000);FusionSettings settings=new FusionSettings().withMode(FusionSettings.Mode.BLEND);
  assertNotNull(RgbPreview.render(camera,90,0,settings,1100));
  FusionImage unpaired=FusionMath.compose(new int[10800],90,0,700,camera,settings,1100);
  assertFalse(unpaired.rgbUsed);assertEquals(-1,unpaired.rgbTime);
 }
 @Test public void outputIsOwnedAndInputPixelsUnchanged() {
  FusionMath.Rgb camera=rgb(1000);int[] before=camera.pixels.clone();
  RgbPreview.Result first=RgbPreview.render(camera,90,0,new FusionSettings(),1000);
  RgbPreview.Result second=RgbPreview.render(camera,90,0,new FusionSettings(),1000);
  assertNotSame(first.pixels,second.pixels);first.pixels[0]=0;
  assertArrayEquals(before,camera.pixels);assertNotEquals(0,second.pixels[0]);
 }
 @Test public void maximumRegistrationOffsetRetainsVisibleCameraIntersection() {
  int[] colors=new int[16*9];Arrays.fill(colors,0xffabcdef);
  for(int rotation:new int[]{0,90,180,270}) for(float x:new float[]{-.5f,.5f}) for(float y:new float[]{-.5f,.5f}) {
   FusionMath.Rgb camera=new FusionMath.Rgb(16,9,colors,1000,90,false,true);
   RgbPreview.Result image=RgbPreview.render(camera,rotation,0,new FusionSettings().withAlignment(x,y,.5f,0,false),1000);
   assertTrue(Arrays.stream(image.pixels).anyMatch(c->c!=RgbPreview.EMPTY_COLOR));
  }
 }
 @Test public void registrationOutsideCameraUsesNeutralPixels() {
  FusionSettings settings=new FusionSettings().withAlignment(.5f,.5f,.5f,0,false);
  RgbPreview.Result image=RgbPreview.render(rgb(1000),90,0,settings,1000);
  assertEquals(RgbPreview.EMPTY_COLOR,image.pixels[0]);
 }
 @Test public void standaloneFrontCornersAreCorrectWithoutAThermalPair() {
  int r=0xffff0000,g=0xff00ff00,b=0xff0000ff,w=0xffffffff;
  int[] raw={r,r,g,g,r,r,g,g,b,b,w,w};
  int[][] expected={{b,r,w,g},{r,g,b,w},{g,w,r,b},{w,b,g,r}};
  FusionMath.Rgb camera=new FusionMath.Rgb(4,3,raw,1000,270,true,true);
  for(int i=0;i<4;i++) {
   int display=i*90,thermal=(90-display+360)%360;
   RgbPreview.Result image=RgbPreview.render(camera,thermal,display,new FusionSettings(),1000);
   assertArrayEquals("front standalone display "+display,expected[i],new int[]{image.pixels[0],image.pixels[image.width-1],image.pixels[(image.height-1)*image.width],image.pixels[image.pixels.length-1]});
  }
  assertArrayEquals(new int[]{r,r,g,g,r,r,g,g,b,b,w,w},camera.pixels);
 }
}
