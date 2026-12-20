package ru.frost.remote;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Exercise the Android codec, including timestamps that match F0/F7 and roll over. */
public final class RemoteVectors {
    private static final int[] TIMES = {0, 127, 128, 240, 247, 8191, 8192, -1};
    private static byte[] parse(String s) {
        byte[] a = new byte[s.length() / 2];
        for (int i = 0; i < a.length; ++i) a[i] = (byte)Integer.parseInt(s.substring(2*i, 2*i+2), 16);
        return a;
    }
    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte v : b) s.append(Integer.toHexString(256 + Wire.u(v)).substring(1));
        return s.toString();
    }
    private static void vector(int time, byte[] answer, int... request) {
        byte[] raw = new byte[request.length];
        for (int i=0; i<raw.length; ++i) raw[i] = (byte)request[i];
        System.out.print(hex(raw) + " " + hex(answer));
        for (byte[] packet : Wire.packets(time, request)) System.out.print(" " + hex(packet));
        System.out.println();
    }
    private static void generate(String path) throws Exception {
        for (String row : Files.readAllLines(Paths.get(path))) {
            String[] cols = row.split(" ");
            vector(240, parse(cols[1]), 126,24);
            vector(247, parse(cols[2]), 126,20,0);
            vector(8191, parse(cols[0]), 126,28,2);
        }
        // R13/R14 block meters. A real 18-byte response takes three notifications.
        vector(127, parse("7e1c01020e07607402000800040100000000"), 126,28,4);
        // Synthetic payloads exercise transport boundaries, not application commands.
        for (int i=0; i<99; ++i) {
            int[] request = new int[2 + i%63];
            byte[] reply = new byte[2+i];
            request[0] = reply[0] = 126;
            request[1] = reply[1] = 58;
            for (int j=2; j<request.length; ++j) request[j] = (17*j+i)&255;
            for (int j=2; j<reply.length; ++j) reply[j] = (byte)(127*j+i);
            vector(TIMES[i%TIMES.length], reply, request);
        }
    }
    private static void verify() throws Exception {
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in, "US-ASCII"));
        Wire wire = new Wire();
        int vectors = 0, packets = 0, max = 0;
        for (String row; (row=input.readLine())!=null;) {
            String[] cols=row.trim().split(" ");
            byte[] expected = parse(cols[0]), result = null;
            max = Math.max(max, cols.length-1);
            for (int i=1; i<cols.length; ++i) {
                byte[] packet=parse(cols[i]);
                if (result!=null || packet.length>20) throw new AssertionError("packet " + packets);
                result=wire.accept(packet);
                ++packets;
            }
            if (!Arrays.equals(expected,result)) throw new AssertionError("response " + vectors);
            if (expected[1]==28 && expected.length==18) {
                Telemetry.Levels levels=new Telemetry.Levels();
                levels.accept(new byte[]{126,28,1,1,14,1,96,116},0);
                levels.accept(result,130);
                if (levels.clips(4,1,130)!=8 || levels.ctl(4,1)!=2) throw new AssertionError("meters");
            }
            ++vectors;
        }
        if (vectors!=109 || max!=12) throw new AssertionError("test coverage");
        System.out.println("PASS Remote Wire -> GATT -> proto_feed -> proto_reply -> Remote Wire: "
                           + vectors + " frames, " + packets + " notifications, max " + max + " per reply");
    }
    public static void main(String[] args) throws Exception {
        if (args.length==1) generate(args[0]);
        else verify();
    }
}
