package dev.cvby.puddingport;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Map;
public class GaiaV4DecoderTest {
    private static final byte[] RESPONSE=hex("ff 04 00 06 00 1d 1b 01 01 64 02 64 03 5e");
    @Test public void parsesThreeBatteriesAtEverySplit() {
        for(int split=1;split<RESPONSE.length;split++) {
            GaiaV4Decoder d=new GaiaV4Decoder();
            assertEquals(0,d.feed(java.util.Arrays.copyOfRange(RESPONSE,0,split)).length);
            byte[][] frames=d.feed(java.util.Arrays.copyOfRange(RESPONSE,split,RESPONSE.length)); assertEquals(1,frames.length);
            Map<Integer,Integer> m=GaiaV4Decoder.batteryLevels(frames[0]);
            assertEquals(Integer.valueOf(100),m.get(1)); assertEquals(Integer.valueOf(100),m.get(2)); assertEquals(Integer.valueOf(94),m.get(3));
        }
    }
    @Test public void parsesConcatenatedFrames() {
        byte[] both=new byte[RESPONSE.length*2]; System.arraycopy(RESPONSE,0,both,0,RESPONSE.length); System.arraycopy(RESPONSE,0,both,RESPONSE.length,RESPONSE.length);
        assertEquals(2,new GaiaV4Decoder().feed(both).length);
    }
    @Test public void rejectsInvalidLevelInsteadOfCoercingToZero() {
        assertFalse(GaiaV4Decoder.batteryLevels(hex("00 1d 1b 01 02 ff")).containsKey(2));
    }
    private static byte[] hex(String s) { String[] p=s.trim().split("\\s+"); byte[] b=new byte[p.length]; for(int i=0;i<p.length;i++) b[i]=(byte)Integer.parseInt(p[i],16); return b; }
}
