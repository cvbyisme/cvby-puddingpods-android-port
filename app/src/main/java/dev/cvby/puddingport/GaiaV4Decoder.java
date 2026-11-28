package dev.cvby.puddingport;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
/** GAIA v4 stream framing and PUDDING battery response decoder. */
public final class GaiaV4Decoder {
    private final ByteArrayOutputStream pending = new ByteArrayOutputStream();
    public synchronized byte[][] feed(byte[] chunk) {
        byte[] old=pending.toByteArray(); pending.reset(); pending.write(old,0,old.length); pending.write(chunk,0,chunk.length);
        byte[] data=pending.toByteArray(); java.util.ArrayList<byte[]> out=new java.util.ArrayList<>(); int pos=0;
        while(data.length-pos>=2) {
            if((data[pos]&255)!=0xff || (data[pos+1]&255)!=0x04) { pos++; continue; }
            if(data.length-pos<4) break;
            int payload=((data[pos+2]&255)<<8)|(data[pos+3]&255);
            if(payload>4096) { pos++; continue; }
            int total=8+payload; if(data.length-pos<total) break;
            out.add(java.util.Arrays.copyOfRange(data,pos+4,pos+total)); pos+=total;
        }
        pending.reset(); if(pos<data.length) pending.write(data,pos,data.length-pos);
        return out.toArray(new byte[0][]);
    }
    /** Valid levels only (0..100), keyed by GAIA component IDs: 1=left, 2=right, 3=case. */
    public static Map<Integer,Integer> batteryLevels(byte[] body) {
        Map<Integer,Integer> result=new HashMap<>();
        if(body==null || body.length<4 || (body[1]&255)!=0x1d || (body[2]&255)!=0x1b || (body[3]&255)!=0x01) return result;
        if(((body.length-4)&1)!=0) return result;
        for(int i=4;i+1<body.length;i+=2) { int id=body[i]&255, level=body[i+1]&255; if(id>=1&&id<=3&&level<=100) result.put(id,level); }
        return result;
    }
}
