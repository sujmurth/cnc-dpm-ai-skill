package com.example.cnc.dpm.snmp;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.cisco.epnm.performance.parser.CommandKey;
import com.cisco.epnm.performance.parser.DeviceOutput;
import com.cisco.epnm.performance.parser.Record;
import com.cisco.epnm.performance.parser.impl.CommandKeyFactory;
import com.cisco.epnm.performance.parser.impl.RecordImpl;
import com.cisco.epnm.performance.parser.snmp.impl.SnmpTableImpl;

/** Replays sample SNMP table rows through the parser. Run with scripts/smoke-test.sh. */
public final class ParserSmokeTest {
    private ParserSmokeTest() {}

    public static void main(String[] args) {
        List<Record> rows = List.of(
                row(4352L, 4L, 3L, 2L),
                row(8384L, 11L, 9L, 7L));
        Map<CommandKey, DeviceOutput> result = new HashMap<>();
        result.put(CommandKeyFactory.createSnmpYangCommandKey(ExampleSnmpParser.SENSOR_PATH),
                new SnmpTableImpl(ExampleSnmpParser.SENSOR_PATH, rows, 123L));

        List<Record> records = new ExampleSnmpParser().parse(null, null, result);
        check(records.size() == 2, "expected 2 records, got " + records.size());
        Record first = records.get(0);
        check(first.getLong(ExampleSnmpParser.PHYSICAL_INDEX, -1) == 4352L, "physical index");
        check(first.getDouble(ExampleSnmpParser.CPU_1MIN, -1) == 4.0, "cpu_1min");
        check(records.get(1).getDouble(ExampleSnmpParser.CPU_15MIN, -1) == 7.0, "cpu_15min");
        records.forEach(r -> System.out.println(r.getAsMap()));
        System.out.println("Parser smoke test passed: " + records.size() + " records");
    }

    private static Record row(long index, long one, long five, long fifteen) {
        Map<String, Object> values = new HashMap<>();
        values.put("cpmCPUTotalPhysicalIndex", index);
        values.put("cpmCPUTotal1minRev", one);
        values.put("cpmCPUTotal5minRev", five);
        values.put("cpmCPUTotal15minRev", fifteen);
        return new RecordImpl(values);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
