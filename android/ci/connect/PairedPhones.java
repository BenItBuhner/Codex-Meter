package dev.bennett.codexmeter;

import java.io.BufferedReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

public final class PairedPhones {
    private final BufferedReader fromServer;
    private final PrintWriter toServer;

    private PairedPhones(Process server) {
        fromServer = server.inputReader(StandardCharsets.UTF_8);
        toServer = new PrintWriter(server.outputWriter(StandardCharsets.UTF_8), true);
    }

    private JSONObject call(int phone, String method, String path, JSONObject data) throws Exception {
        toServer.println(new JSONObject().put("phone", phone).put("method", method).put("path", path).put("body", data));
        String line = fromServer.readLine();
        if (line == null) throw new AssertionError("Connect test server closed early");
        return new JSONObject(line);
    }

    private long clock(long advance) throws Exception {
        return call(0, "clock", "", new JSONObject().put("advance", advance)).getLong("now");
    }

    private void expect(int value) throws Exception {
        JSONObject usage = call(0, "usage", "", null);
        if (usage.getInt("usedPercent") != value || usage.getInt("leftPercent") != 100 - value) {
            throw new AssertionError("Unexpected MCP reading");
        }
        System.out.println("Read-only MCP returned " + value + "% used");
    }

    private static UsageSnapshot reading(int used, long time) {
        return new UsageSnapshot("private", true, false, new UsageWindow(used, 18000, 0, 0), null, time);
    }

    private void test() throws Exception {
        String salt = "AAAAAAAAAAAAAAAAAAAAAA";
        char[] phrase = "synthetic device pairing fixture".toCharArray();
        ConnectMeters first = new ConnectMeters(ConnectMeters.unlock(phrase, new byte[16]));
        ConnectMeters second = new ConnectMeters(ConnectMeters.unlock(phrase, new byte[16]));
        ConnectMeters.Transport one = (method, path, body) -> call(0, method, path, body);
        ConnectMeters.Transport two = (method, path, body) -> call(1, method, path, body);
        first.add(UsageProvider.CODEX, "fixture", reading(37, clock(0)), true);
        first.exchange(one, salt);
        expect(37);
        JSONArray remote = second.exchange(two, salt);
        if (remote.getJSONObject(0).getJSONObject("summary").getJSONArray("windows")
                .getJSONObject(0).getInt("usedPercent") != 37) throw new AssertionError("Reader missed first snapshot");
        second.add(UsageProvider.CODEX, "fixture", reading(42, clock(1000)), true);
        second.exchange(two, salt);
        expect(37);
        second.add(UsageProvider.CODEX, "fixture", reading(55, clock(660000)), true);
        second.exchange(two, salt);
        expect(55);
        String ref = first.reference("codex", "fixture");
        JSONArray points = first.history(one, ref, clock(0));
        if (points.length() != 2) throw new AssertionError("Expected two history buckets");
        if (points.getJSONObject(0).getLong("at") <= points.getJSONObject(1).getLong("at")) {
            throw new AssertionError("History must be newest first");
        }
        System.out.println("Verified two encrypted history buckets and device takeover");
    }

    public static void main(String[] args) throws Exception {
        Process server = new ProcessBuilder("node", "android/ci/connect/service.mjs")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        PairedPhones test = new PairedPhones(server);
        try (PrintWriter input = test.toServer) {
            test.test();
            input.flush();
        }
        if (server.waitFor() != 0) throw new AssertionError("Server failed");
    }
}
