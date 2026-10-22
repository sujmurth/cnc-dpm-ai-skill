package com.cisco.cw.custom.cisco.npuresources;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.cisco.epnm.performance.DeviceKey;
import com.cisco.epnm.performance.PolicyKey;
import com.cisco.epnm.performance.parser.CommandKey;
import com.cisco.epnm.performance.parser.DeviceOutput;
import com.cisco.epnm.performance.parser.GenericRecordProperty;
import com.cisco.epnm.performance.parser.KPIRecord;
import com.cisco.epnm.performance.parser.Parser;
import com.cisco.epnm.performance.parser.Record;
import com.cisco.epnm.performance.parser.gnmi.GnmiDeviceOutput;
import com.cisco.epnm.performance.parser.impl.GnmiCommandKeyImpl;
import com.cisco.epnm.performance.parser.impl.KPIRecordImpl;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Parses Cisco 8000 NPU hardware resource utilization
 * (show controllers npu resources all location all) from the gNMI sensor
 * Cisco-IOS-XR-8000-platforms-npu-resources-oper:hw-resources-datas/hw-resources-data.
 * Emits one resource-level summary record per location / resource / NPU for the headline resources
 * (central-em, lpm-tcam, stage1/stage2 lb-group/lb-member).
 *
 * CNC splits the notification per gNMI list instance, so a bank arrives as its own update keyed by
 * node-node-name, hw-resources-data-resource, npu-hwr-npu-id and bank-bank-id (the ids are not leaves),
 * while asic-name / cmd-invalid arrive in a separate resource-level update.
 */
public class CiscoIOSXR8kNPUResourcesParser implements Parser {

    private static final String MODULE = "Cisco-IOS-XR-8000-platforms-npu-resources-oper";

    public static final String SENSOR_PATH =
            "Cisco-IOS-XR-platforms-ofa-oper/ofa/stats/nodes/node/" + MODULE + ":hw-resources-datas/hw-resources-data";

    private static final String KEY_LOCATION = "node-node-name";
    private static final String KEY_RESOURCE = "hw-resources-data-resource";
    private static final String KEY_NPU = "npu-hwr-npu-id";
    private static final String KEY_BANK = "bank-bank-id";
    private static final String KEY_LT = "lt-hwr-name";

    public static final GenericRecordProperty LOCATION = new GenericRecordProperty("location");
    public static final GenericRecordProperty RESOURCE_TYPE = new GenericRecordProperty("resource_type");
    public static final GenericRecordProperty NPU_ID = new GenericRecordProperty("npu_id");
    public static final GenericRecordProperty BANK_ID = new GenericRecordProperty("bank_id");
    public static final GenericRecordProperty ASIC_NAME = new GenericRecordProperty("asic_name");
    public static final GenericRecordProperty BANK_NAME = new GenericRecordProperty("bank_name");
    public static final GenericRecordProperty MAX_ENTRIES = new GenericRecordProperty("max_entries");
    public static final GenericRecordProperty INUSE_ENTRIES = new GenericRecordProperty("inuse_entries");
    public static final GenericRecordProperty UTILIZATION = new GenericRecordProperty("utilization_pct");
    public static final GenericRecordProperty OOR_STATE = new GenericRecordProperty("oor_state");
    public static final GenericRecordProperty OOR_STATE_NAME = new GenericRecordProperty("oor_state_name");
    public static final GenericRecordProperty OOR_CHANGE_COUNT = new GenericRecordProperty("oor_change_count");
    public static final GenericRecordProperty YELLOW_OOR_THRESHOLD = new GenericRecordProperty("yellow_oor_threshold");
    public static final GenericRecordProperty RED_OOR_THRESHOLD = new GenericRecordProperty("red_oor_threshold");

    /**
     * Resources charted on the dashboard (the "show controllers npu resources ?" headline set), in normalized form
     * (lower case, no '-' or '_').
     */
    static final Set<String> HEADLINE_RESOURCES = Set.of(
            "centralem", "lpmtcam", "stage1lbgroup", "stage1lbmember", "stage2lbgroup", "stage2lbmember");

    static String normalize(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
    }

    /**
     * Keeps only the resource-level summary row that the CLI shows under "Current Hardware Usage": the bank whose
     * name equals the resource (e.g. lpm_tcam), not its sub-banks (v4_lpm, acl_v4_lpm, ...). This yields one series
     * per resource / NPU instead of hundreds.
     */
    static boolean isHeadlineSummary(KPIRecord record) {
        String resource = normalize(record.getString(RESOURCE_TYPE, ""));
        if (!HEADLINE_RESOURCES.contains(resource)) {
            return false;
        }
        String bankName = record.getString(BANK_NAME, null);
        if (bankName == null || bankName.isEmpty()) {
            return record.getInteger(BANK_ID, -1) == 0;
        }
        return normalize(bankName).equals(resource);
    }

    /** Numeric OOR state so the value can be graphed and thresholded: 0=Green, 1=Yellow, 2=Red. */
    static Integer oorStateCode(String state) {
        if (state == null) {
            return null;
        }
        switch (state.trim().toLowerCase(Locale.ROOT)) {
            case "green": return 0;
            case "yellow": return 1;
            case "red": return 2;
            default: return null;
        }
    }

    @Override
    public List<Record> parse(DeviceKey device, PolicyKey policy, Map<CommandKey, DeviceOutput> deviceResult) {
        DeviceOutput output = deviceResult.get(new GnmiCommandKeyImpl(SENSOR_PATH));
        if (!(output instanceof GnmiDeviceOutput gnmiOutput) || gnmiOutput.getUpdates() == null) {
            return Collections.emptyList();
        }

        Map<String, String> asicByResource = new HashMap<>();
        Set<String> invalidResources = new HashSet<>();
        Map<String, KPIRecord> records = new LinkedHashMap<>();

        for (GnmiDeviceOutput.GnmiDeviceUpdate update : gnmiOutput.getUpdates()) {
            Map<String, String> keys = update.getKeys() == null ? Map.of() : update.getKeys();
            String resource = keys.get(KEY_RESOURCE);
            JsonNode data = unwrap(update.getData());
            if (resource == null || resource.isEmpty() || data == null || keys.containsKey(KEY_LT)) {
                continue;
            }
            String location = keys.getOrDefault(KEY_LOCATION, "");
            String resourceKey = location + "|" + resource;

            if (data.hasNonNull("asic-name")) {
                asicByResource.put(resourceKey, data.path("asic-name").asText());
            }
            if (Boolean.TRUE.equals(flag(data.path("cmd-invalid")))) {
                invalidResources.add(resourceKey);
            }

            List<JsonNode> npus = asList(data.path("npu-hwr"));
            if (keys.containsKey(KEY_BANK)) {
                // Split form: exactly one npu-hwr/bank instance whose ids are in the gNMI keys.
                Integer npuId = toInt(keys.get(KEY_NPU));
                Integer bankId = toInt(keys.get(KEY_BANK));
                if (npuId == null || bankId == null || npus.isEmpty()) {
                    continue;
                }
                for (JsonNode bank : asList(npus.get(0).path("bank"))) {
                    merge(records, location, resource, npuId, bankId, bank);
                }
            } else if (!keys.containsKey(KEY_NPU)) {
                // Fully nested form: ids are leaves inside the list entries.
                for (JsonNode npu : npus) {
                    if (!npu.has("npu-id")) {
                        continue;
                    }
                    for (JsonNode bank : asList(npu.path("bank"))) {
                        if (bank.has("bank-id")) {
                            merge(records, location, resource, npu.path("npu-id").asInt(), bank.path("bank-id").asInt(), bank);
                        }
                    }
                }
            }
        }

        List<Record> result = new ArrayList<>();
        for (Map.Entry<String, KPIRecord> e : records.entrySet()) {
            KPIRecord record = e.getValue();
            String resourceKey = record.getString(LOCATION, "") + "|" + record.getString(RESOURCE_TYPE, "");
            if (invalidResources.contains(resourceKey) || record.getLong(INUSE_ENTRIES, -1L) < 0
                    || !isHeadlineSummary(record)) {
                continue;
            }
            record.put(ASIC_NAME, asicByResource.getOrDefault(resourceKey, ""));
            result.add(record);
        }
        return result;
    }

    private static void merge(Map<String, KPIRecord> records, String location, String resource, int npuId, int bankId,
            JsonNode bank) {
        if (Boolean.FALSE.equals(flag(bank.path("is-bank-valid")))) {
            return;
        }
        KPIRecord record = records.computeIfAbsent(location + "|" + resource + "|" + npuId + "|" + bankId, k -> {
            KPIRecord r = new KPIRecordImpl();
            r.put(LOCATION, location);
            r.put(RESOURCE_TYPE, resource);
            r.put(NPU_ID, npuId);
            r.put(BANK_ID, bankId);
            return r;
        });
        if (bank.hasNonNull("bank-name")) {
            record.put(BANK_NAME, bank.path("bank-name").asText());
        }

        JsonNode counter = bank.path("counter");
        if (counter.has("inuse-entries") && !Boolean.FALSE.equals(flag(counter.path("is-counter-valid")))) {
            long inuse = counter.path("inuse-entries").asLong();
            record.put(INUSE_ENTRIES, inuse);
            // Some banks (e.g. LPM) flag is-max-valid=false because max is an estimate of a shared table;
            // the CLI still reports it, so keep it and compute utilization against it.
            long max = counter.path("max-entries").asLong(0);
            if (counter.has("max-entries")) {
                record.put(MAX_ENTRIES, max);
            }
            if (max > 0) {
                record.put(UTILIZATION, Math.round(inuse * 10000.0 / max) / 100.0);
            }
        }

        JsonNode oor = bank.path("oor-state");
        if (oor.isObject() && !Boolean.FALSE.equals(flag(oor.path("is-oor-valid")))) {
            String state = oor.hasNonNull("oor-state") ? oor.path("oor-state").asText() : null;
            Integer code = oorStateCode(state);
            if (code != null) {
                record.put(OOR_STATE, code);
                record.put(OOR_STATE_NAME, state);
            }
            if (oor.has("oor-change-count")) {
                record.put(OOR_CHANGE_COUNT, oor.path("oor-change-count").asLong());
            }
            if (oor.has("yellow-oor-threshold")) {
                record.put(YELLOW_OOR_THRESHOLD, oor.path("yellow-oor-threshold").asInt());
            }
            if (oor.has("red-oor-threshold")) {
                record.put(RED_OOR_THRESHOLD, oor.path("red-oor-threshold").asInt());
            }
        }
    }

    /** Boolean value of a flag leaf, or null when the leaf is absent. */
    private static Boolean flag(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        return !"false".equalsIgnoreCase(node.asText());
    }

    private static Integer toInt(String s) {
        try {
            return s == null ? null : Integer.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** gNMI updates may carry the full path from ofa/... or only the list entry; return the list entry. */
    private static JsonNode unwrap(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode n = node.path("ofa").path("stats").path("nodes").path("node");
        if (n.isArray() && n.size() > 0) {
            n = n.get(0);
        }
        if (!n.isMissingNode()) {
            node = n;
        }
        for (String container : new String[] {MODULE + ":hw-resources-datas", "hw-resources-datas"}) {
            if (node.has(container)) {
                node = node.path(container);
                break;
            }
        }
        if (node.has("hw-resources-data")) {
            node = node.path("hw-resources-data");
            if (node.isArray()) {
                node = node.size() > 0 ? node.get(0) : null;
            }
        }
        return node;
    }

    private static List<JsonNode> asList(JsonNode node) {
        List<JsonNode> list = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(list::add);
        } else if (node.isObject()) {
            list.add(node);
        }
        return list;
    }
}
