package com.kisa.naverroute;
import java.util.*;import java.io.*;
/** DA5 extension offsets occupy the upper 24 bits of the word at row byte 16.
 * Conditional-time payloads are preserved as opaque original bytes, never inferred from wall time.
 */
final class DangerData {
 static byte[] extras(byte[] block)throws Exception{int count=EngineImporter.u16(block,0),length=EngineImporter.u32(block,8),start=12+28*count;EngineImporter.require(length>=0&&(long)start+length==block.length,"DA5 extension bounds");for(int i=0;i<count;i++){byte[] row=Arrays.copyOfRange(block,12+i*28,40+i*28);int offset=offset(row);EngineImporter.require(offset<=length,"DA5 extra offset");if((row[8]&1)!=0)EngineImporter.require((long)offset+16<=length,"DA5 conditional-time bounds");}return Arrays.copyOfRange(block,start,block.length);}
 static int offset(byte[] row){return (row[17]&255)|((row[18]&255)<<8)|((row[19]&255)<<16);}
 static void rebase(byte[] row,int base)throws Exception{long n=(long)offset(row)+base;EngineImporter.require(n<=0xffffff,"DA5 extension offset limit");for(int i=0;i<3;i++)row[17+i]=(byte)(n>>>(8*i));}
 static byte[] write(byte[] originalHeader,int count,byte[] rows,byte[] extras)throws Exception{EngineImporter.require(rows.length==28*count,"DA5 rows size");byte[] header=Arrays.copyOf(originalHeader,12);EngineImporter.p16(header,0,count);EngineImporter.p32(header,8,extras.length);ByteArrayOutputStream b=new ByteArrayOutputStream();EngineImporter.add(b,header);EngineImporter.add(b,rows);EngineImporter.add(b,extras);byte[] out=b.toByteArray();extras(out);return out;}
}
