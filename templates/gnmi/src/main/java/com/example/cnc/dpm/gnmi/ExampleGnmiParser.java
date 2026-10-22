package com.example.cnc.dpm.gnmi;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.cisco.epnm.performance.DeviceKey;
import com.cisco.epnm.performance.PolicyKey;
import com.cisco.epnm.performance.parser.CommandKey;
import com.cisco.epnm.performance.parser.DeviceOutput;
import com.cisco.epnm.performance.parser.GenericRecordProperty;
import com.cisco.epnm.performance.parser.Parser;
import com.cisco.epnm.performance.parser.Record;
import com.cisco.epnm.performance.parser.gnmi.GnmiDeviceOutput;
import com.cisco.epnm.performance.parser.impl.KPIRecordImpl;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * TEMPLATE: gNMI parser.
 * Reads Cisco-IOS-XR-wdsysmon-fd-oper/system-monitoring/cpu-utilization and returns one record per node.
 * Each gNMI update has list keys (for example the node name) and a JSON data body. Before relying on a
 * key or leaf name, check one real update from your device and XR release.
 */
public final class ExampleGnmiParser implements Parser {

    public static final String SENSOR_PATH = "Cisco-IOS-XR-wdsysmon-fd-oper/system-monitoring/cpu-utilization";

    // Property names must match the column names in custompolicy/custom_ExampleGnmiKpi.json.
    public static final GenericRecordProperty LOCATION = new GenericRecordProperty("location");
    public static final GenericRecordProperty CPU_1MIN = new GenericRecordProperty("cpu_1min");
    public static final GenericRecordProperty CPU_5MIN = new GenericRecordProperty("cpu_5min");
    public static final GenericRecordProperty CPU_15MIN = new GenericRecordProperty("cpu_15min");

    @Override
    public List<Record> parse(DeviceKey device, PolicyKey policy, Map<CommandKey, DeviceOutput> deviceResult) {
        List<Record> records = new ArrayList<>();
        if (deviceResult == null) {
            return records;
        }
        for (DeviceOutput output : deviceResult.values()) {
            if (!(output instanceof GnmiDeviceOutput gnmi) || gnmi.getUpdates() == null) {
                continue;
            }
            for (GnmiDeviceOutput.GnmiDeviceUpdate update : gnmi.getUpdates()) {
                JsonNode data = update.getData();
                String location = location(update.getKeys(), data);
                JsonNode one = data == null ? null : data.findValue("total-cpu-one-minute");
                if (location == null || one == null) {
                    continue;
                }
                KPIRecordImpl record = new KPIRecordImpl();
                record.put(LOCATION, location);
                record.put(CPU_1MIN, one.asDouble());
                record.put(CPU_5MIN, data.findPath("total-cpu-five-minute").asDouble());
                record.put(CPU_15MIN, data.findPath("total-cpu-fifteen-minute").asDouble());
                records.add(record);
            }
        }
        return records;
    }

    /** The node name is a list key; CNC prefixes keys with the list name, so match on the suffix. */
    private static String location(Map<String, String> keys, JsonNode data) {
        if (keys != null) {
            for (Map.Entry<String, String> key : keys.entrySet()) {
                if (key.getKey().endsWith("node-name")) {
                    return key.getValue();
                }
            }
        }
        JsonNode name = data == null ? null : data.findValue("node-name");
        return name == null ? null : name.asText();
    }
}
