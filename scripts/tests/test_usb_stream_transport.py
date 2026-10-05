"""Regression for comparison toggle/reconnect in the actual USB stream loop.

Only Android transport/clock and the unrelated thermal evaluator are stand-ins.
Synthetic complete frames expose lost bytes from speculative timeout reads.
No device, native binary, private capture or Android SDK is required.
"""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]

STUBS = {'android/os/SystemClock.java': 'package android.os;\n'
                                'public class SystemClock { public static long time; public static '
                                'long elapsedRealtime(){return time;} }',
 'android/hardware/usb/UsbConstants.java': 'package android.hardware.usb;\n'
                                           'public class UsbConstants { public static final int '
                                           'USB_ENDPOINT_XFER_BULK=2,USB_DIR_IN=128; }',
 'android/hardware/usb/UsbEndpoint.java': 'package android.hardware.usb;\n'
                                          'public class UsbEndpoint { public int direction=128; '
                                          'public int getType(){return 2;} public int '
                                          'getDirection(){return direction;} public int '
                                          'getAddress(){return direction|1;} }',
 'android/hardware/usb/UsbInterface.java': 'package android.hardware.usb;\n'
                                           'public class UsbInterface { public int '
                                           'getAlternateSetting(){return 1;} public int '
                                           'getEndpointCount(){return 2;} public UsbEndpoint '
                                           'getEndpoint(int i){return new UsbEndpoint();} public '
                                           'int getId(){return 0;} }',
 'android/hardware/usb/UsbDevice.java': 'package android.hardware.usb;\n'
                                        'public class UsbDevice { public int getVendorId(){return '
                                        '0x525;} public int getProductId(){return 0xa4a0;} public '
                                        'int getInterfaceCount(){return 1;} public UsbInterface '
                                        'getInterface(int i){return new UsbInterface();} }',
 'android/hardware/usb/UsbManager.java': 'package android.hardware.usb;\n'
                                         'public class UsbManager { public UsbDeviceConnection '
                                         'openDevice(UsbDevice d){return null;} }',
 'android/hardware/usb/UsbDeviceConnection.java': 'package android.hardware.usb;\n'
                                                  'public class UsbDeviceConnection { public '
                                                  'boolean claimInterface(UsbInterface i,boolean '
                                                  'force){return true;} public boolean '
                                                  'setInterface(UsbInterface i){return true;} '
                                                  'public boolean releaseInterface(UsbInterface '
                                                  'i){return true;} public void close(){} public '
                                                  'int bulkTransfer(UsbEndpoint e,byte[] b,int '
                                                  'n,int t){return bulkTransfer(e,b,0,n,t);} '
                                                  'public int bulkTransfer(UsbEndpoint e,byte[] '
                                                  'b,int o,int n,int t){return -1;} }',
 'com/zane/cb360/DiagnosticLog.java': 'package com.zane.cb360;\n'
                                      'public class DiagnosticLog { public void add(String s){} '
                                      'public void clearCapture(){} public void parameters(byte[] '
                                      'b){} public void calibrationK(byte[] b){} public void '
                                      'page(int p,byte[] b){} public void frame(byte[] b,String '
                                      'd,long t){} }',
 'com/zane/cb360/ThermalProcessor.java': 'package com.zane.cb360;\n'
                                         'import com.zane.cb360.protocol.Cb360Calibration;\n'
                                         'public class ThermalProcessor {\n'
                                         ' public static class Settings { public boolean '
                                         'comparison; public Settings(float d){} }\n'
                                         ' public static class Frame { public String '
                                         'diagnostic="{}",reason; public long time; public int '
                                         'x,y; public float temperature=30; }\n'
                                         ' public Settings settings; public UsbSession owner; '
                                         'public boolean toggle; public int delivered;\n'
                                         ' public ThermalProcessor(Cb360Calibration '
                                         'c,DiagnosticLog l,String f){}\n'
                                         ' public void '
                                         'setAutoCalibrationLevel(AutoCalibrationLevel l){} public '
                                         'int requiredIndex(){return -1;} public int '
                                         'activeIndex(){return 4;} public int '
                                         'profileCount(){return 6;}\n'
                                         ' public boolean canStartCorrection(){return false;} '
                                         'public boolean wantsShutter(long n,Settings s){return '
                                         'false;} public String automaticCorrectionReason(long '
                                         'n,Settings s){return null;}\n'
                                         ' public boolean sceneCorrectionRequested(Settings '
                                         's){return false;} public Cb360ShutterCycle.Mode '
                                         'correctionMode(long n,Settings s,boolean f){return '
                                         'Cb360ShutterCycle.Mode.FULL_NUC;}\n'
                                         ' public void beginCorrection(Cb360ShutterCycle.Mode m){} '
                                         'public void correctionFinished(Cb360ShutterCycle.Mode '
                                         'm){} public void correctionStarted(long n,boolean s){} '
                                         'public boolean hasShutterReference(){return true;} '
                                         'public void invalidateReference(){} public void '
                                         'close(){}\n'
                                         ' public Frame process(byte[] b){ delivered++; if(toggle '
                                         '&& delivered==2) owner.settings.comparison=true; '
                                         'if(delivered>=12)owner.stop(); Frame f=new '
                                         'Frame();f.time=android.os.SystemClock.time;return f; }\n'
                                         '}',
 'com/zane/cb360/TransportRepro.java': 'package com.zane.cb360;\n'
                                       'import android.hardware.usb.*;import '
                                       'android.os.SystemClock;import java.lang.reflect.*;import '
                                       'java.util.*;\n'
                                       'public class TransportRepro {\n'
                                       ' static class SlowEndpoint extends UsbDeviceConnection {\n'
                                       '  final byte[] frame=new byte[22320]; int '
                                       'cursor,shortTimeouts;\n'
                                       '  '
                                       'SlowEndpoint(){frame[0]=0x55;frame[1]=(byte)0xaa;frame[4]=120;frame[6]=92;frame[30]=4;}\n'
                                       '  @Override public int bulkTransfer(UsbEndpoint e,byte[] '
                                       'b,int off,int n,int timeout){\n'
                                       '   if(e.getDirection()!=128)return n;\n'
                                       '   int count=Math.min(n,frame.length-cursor);\n'
                                       '   '
                                       'System.arraycopy(frame,cursor,b,off,count);cursor=(cursor+count)%frame.length;\n'
                                       '   SystemClock.time+=timeout<=1?1:20;\n'
                                       '   if(timeout<=1){shortTimeouts++;return -1;}\n'
                                       '   return count;\n'
                                       '  }\n'
                                       ' }\n'
                                       ' static void field(Object o,String name,Object '
                                       'value)throws Exception{Field '
                                       'f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);}\n'
                                       ' static String scenario(boolean initiallyEnabled,boolean '
                                       'toggle)throws Exception{\n'
                                       '  SystemClock.time=0; UsbSession s=new UsbSession(new '
                                       'UsbManager(),new UsbDevice(),new DiagnosticLog());\n'
                                       '  s.settings.comparison=initiallyEnabled; SlowEndpoint '
                                       'usb=new SlowEndpoint(); ThermalProcessor p=new '
                                       'ThermalProcessor(null,new '
                                       'DiagnosticLog(),null);p.owner=s;p.toggle=toggle;\n'
                                       '  field(s,"connection",usb);field(s,"in",new '
                                       'UsbEndpoint());field(s,"processor",p);\n'
                                       '  String error=null;Method '
                                       'stream=UsbSession.class.getDeclaredMethod("stream");stream.setAccessible(true);\n'
                                       '  try{stream.invoke(s);}catch(InvocationTargetException '
                                       'e){error=e.getCause().getMessage();}\n'
                                       '  String result="frames="+p.delivered+" '
                                       'short_timeout_reads="+usb.shortTimeouts+" error="+error;\n'
                                       '  '
                                       'System.out.println((initiallyEnabled?"reconnect-enabled":toggle?"single-then-enable":"single-control")+" '
                                       '"+result);\n'
                                       '  return p.delivered>=12 && error==null?null:result;\n'
                                       ' }\n'
                                       ' public static void main(String[] args)throws Exception{\n'
                                       '  if(scenario(false,false)!=null)throw new '
                                       'AssertionError("control stream must work");\n'
                                       '  String '
                                       'toggle=scenario(false,true),reconnect=scenario(true,false);\n'
                                       '  if(toggle!=null || reconnect!=null)throw new '
                                       'AssertionError("Comparison stalls stream: '
                                       'toggle="+toggle+"; reconnect="+reconnect);\n'
                                       '  System.out.println("PASS comparison toggle and enabled '
                                       'reconnect preserve complete frames");\n'
                                       ' }\n'
                                       '}'}

@unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required for USB stream regression")
class UsbComparisonTransportTests(unittest.TestCase):
    def test_toggle_and_enabled_reconnect_preserve_frames_with_slow_endpoint(self):
        with tempfile.TemporaryDirectory(prefix="mobile-ir-usb-test-") as folder:
            root = Path(folder)
            sources = root / "src"
            classes = root / "classes"
            classes.mkdir()
            for name, data in STUBS.items():
                path = sources / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(data)
            production = ROOT / "android/app/src/main/java/com/zane/cb360"
            actual = [production / p for p in ("UsbSession.java", "UsbReader.java", "StreamingFrameBatch.java", "AutoCalibrationLevel.java", "Cb360ShutterCycle.java", "protocol/Protocol.java", "protocol/FrameAssembler.java", "protocol/Cb360Calibration.java")]
            built = subprocess.run(["javac", "-d", str(classes), *map(str, sources.rglob("*.java")), *map(str, actual)], capture_output=True, text=True)
            self.assertEqual(built.returncode, 0, built.stdout + built.stderr)
            result = subprocess.run(["java", "-cp", str(classes), "com.zane.cb360.TransportRepro"], capture_output=True, text=True, timeout=10)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn("PASS comparison toggle and enabled reconnect preserve complete frames", result.stdout)
            self.assertEqual(result.stdout.count("short_timeout_reads=0 error=null"), 3)

if __name__ == "__main__":
    unittest.main()
