package com.example.cnc.dpm.gnmi;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.cisco.epnm.performance.parser.CommandKey;
import com.cisco.epnm.performance.parser.DeviceOutput;
import com.cisco.epnm.performance.parser.Record;
import com.cisco.epnm.performance.parser.gnmi.GnmiDeviceOutput.GnmiDeviceUpdate;
import com.cisco.epnm.performance.parser.gnmi.GnmiDeviceOutputImpl;
import com.cisco.epnm.performance.parser.impl.GnmiCommandKeyImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Replays sample gNMI updates through the parser. Run with scripts/smoke-test.sh. */
public final class ParserSmokeTest {
    private ParserSmokeTest() {}

    public static void main(String[] args) throws Exception {
        JsonNode fixture;
        try (InputStream in = ParserSmokeTest.class.getResourceAsStream("/sample_gnmi_updates.json")) {
            fixture = new ObjectMapper().readTree(in);
        }
        List<GnmiDeviceUpdate> updates = new ArrayList<>();
        for (JsonNode u : fixture) {
            Map<String, String> keys = new HashMap<>();
            u.get("keys").fields().forEachRemaining(e -> keys.put(e.getKey(), e.getValue().asText()));
            updates.add(new GnmiDeviceUpdate(keys, u.get("data"), 123L));
        }
        Map<CommandKey, DeviceOutput> result = new HashMap<>();
        result.put(new GnmiCommandKeyImpl(ExampleGnmiParser.SENSOR_PATH), new GnmiDeviceOutputImpl(updates, 123L));

        List<Record> records = new ExampleGnmiParser().parse(null, null, result);
        check(records.size() == 2, "expected 2 records, got " + records.size());
        Record rp = find(records, "0/RP0/CPU0");
        check(rp.getDouble(ExampleGnmiParser.CPU_1MIN, -1) == 4.0, "rp cpu_1min");
        check(rp.getDouble(ExampleGnmiParser.CPU_15MIN, -1) == 2.0, "rp cpu_15min");
        Record lc = find(records, "0/0/CPU0");
        check(lc.getDouble(ExampleGnmiParser.CPU_5MIN, -1) == 9.0, "wrapped payload cpu_5min");
        records.forEach(r -> System.out.println(r.getAsMap()));
        System.out.println("Parser smoke test passed: " + records.size() + " records");
    }

    private static Record find(List<Record> records, String location) {
        return records.stream().filter(r -> location.equals(r.getString(ExampleGnmiParser.LOCATION, null)))
                .findFirst().orElseThrow(() -> new AssertionError("missing " + location));
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
