package com.example.cnc.dpm.snmp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.cisco.epnm.performance.DeviceKey;
import com.cisco.epnm.performance.PolicyKey;
import com.cisco.epnm.performance.models.parser.SnmpYangRecordProperty;
import com.cisco.epnm.performance.parser.CommandKey;
import com.cisco.epnm.performance.parser.DeviceOutput;
import com.cisco.epnm.performance.parser.GenericRecordProperty;
import com.cisco.epnm.performance.parser.Parser;
import com.cisco.epnm.performance.parser.Record;
import com.cisco.epnm.performance.parser.impl.KPIRecordImpl;
import com.cisco.epnm.performance.parser.snmp.SnmpTable;

/**
 * TEMPLATE: SNMP parser (SNMPYANG collection).
 * CNC walks the MIB table in the profile's sensorPath and passes one SnmpTable whose rows contain
 * the columns listed in columnFilter. Read each column with a SnmpYangRecordProperty of the same name.
 */
public final class ExampleSnmpParser implements Parser {

    public static final String SENSOR_PATH = "CISCO-PROCESS-MIB:CISCO-PROCESS-MIB/cpmCPUTotalTable/cpmCPUTotalEntry";

    // MIB columns: names must match the profile's columnFilter.
    static final SnmpYangRecordProperty PHYSICAL_INDEX_COL = new SnmpYangRecordProperty("cpmCPUTotalPhysicalIndex");
    static final SnmpYangRecordProperty CPU_1MIN_COL = new SnmpYangRecordProperty("cpmCPUTotal1minRev");
    static final SnmpYangRecordProperty CPU_5MIN_COL = new SnmpYangRecordProperty("cpmCPUTotal5minRev");
    static final SnmpYangRecordProperty CPU_15MIN_COL = new SnmpYangRecordProperty("cpmCPUTotal15minRev");

    // KPI columns: names must match custompolicy/custom_ExampleSnmpKpi.json.
    public static final GenericRecordProperty PHYSICAL_INDEX = new GenericRecordProperty("physical_index");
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
            if (!(output instanceof SnmpTable table) || table.isEmpty()) {
                continue;
            }
            for (Record row : table.getRecords()) {
                long index = row.getLong(PHYSICAL_INDEX_COL, -1);
                long oneMin = row.getLong(CPU_1MIN_COL, -1);
                if (index < 0 || oneMin < 0) {
                    continue;
                }
                KPIRecordImpl record = new KPIRecordImpl();
                record.put(PHYSICAL_INDEX, index);
                record.put(CPU_1MIN, (double) oneMin);
                record.put(CPU_5MIN, (double) row.getLong(CPU_5MIN_COL, 0));
                record.put(CPU_15MIN, (double) row.getLong(CPU_15MIN_COL, 0));
                records.add(record);
            }
        }
        return records;
    }
}
