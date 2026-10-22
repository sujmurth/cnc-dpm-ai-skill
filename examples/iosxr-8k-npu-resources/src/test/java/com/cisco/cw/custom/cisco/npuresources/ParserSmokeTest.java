package com.cisco.cw.custom.cisco.npuresources;

import static com.cisco.cw.custom.cisco.npuresources.CiscoIOSXR8kNPUResourcesParser.*;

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

/** Small executable parser check; run with the Maven test classpath. */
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
        result.put(new GnmiCommandKeyImpl(SENSOR_PATH), new GnmiDeviceOutputImpl(updates, 123L));

        List<Record> records = new CiscoIOSXR8kNPUResourcesParser().parse(null, null, result);
        records.forEach(r -> System.out.println(r.getAsMap()));

        check(records.size() == 4, "expected 4 records, got " + records.size());

        Record em = find(records, "0/RP0/CPU0", "central-em", 0);
        check(em.getLong(MAX_ENTRIES, -1) == 1048576, "central-em max");
        check(em.getLong(INUSE_ENTRIES, -1) == 262144, "central-em inuse");
        check(em.getDouble(UTILIZATION, -1) == 25.0, "central-em util");
        check(em.getLong(OOR_STATE, -1) == 0, "central-em oor green");
        check("Q200".equals(em.getString(ASIC_NAME, null)), "asic name");

        Record lpm0 = find(records, "0/1/CPU0", "lpm-tcam", 0);
        check(lpm0.getDouble(UTILIZATION, -1) == 85.0, "lpm npu0 util");
        check(lpm0.getLong(OOR_STATE, -1) == 1, "lpm npu0 yellow");
        check(lpm0.getLong(OOR_CHANGE_COUNT, -1) == 3, "lpm npu0 change count");

        Record lpm1 = find(records, "0/1/CPU0", "lpm-tcam", 1);
        check(lpm1.getDouble(UTILIZATION, -1) == 97.0, "lpm npu1 util");
        check(lpm1.getLong(OOR_STATE, -1) == 2, "lpm npu1 red");
        check(lpm1.getLong(RED_OOR_THRESHOLD, -1) == 95, "red threshold");

        Record lb = find(records, "0/1/CPU0", "stage1-lb-group", 0);
        check(lb.getDouble(UTILIZATION, -1) == -1, "util must be absent when max=0");
        check(lb.getLong(RED_OOR_THRESHOLD, -1) == -1, "threshold must be absent when not reported");

        System.out.println("Parser smoke test passed: " + records.size() + " records");
    }

    private static Record find(List<Record> records, String loc, String res, int npu) {
        return records.stream()
                .filter(r -> loc.equals(r.getString(LOCATION, null))
                        && res.equals(r.getString(RESOURCE_TYPE, null))
                        && r.getLong(NPU_ID, -1) == npu)
                .findFirst().orElseThrow(() -> new AssertionError("missing " + loc + " " + res + " npu " + npu));
    }

    private static void check(boolean ok, String msg) {
        if (!ok) {
            throw new AssertionError(msg);
        }
    }
}
