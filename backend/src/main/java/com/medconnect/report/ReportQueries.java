package com.medconnect.report;

import com.medconnect.report.ReportDtos.ClinicSummary;
import com.medconnect.report.ReportDtos.Count;
import com.medconnect.report.ReportDtos.DiagnosisCount;
import com.medconnect.report.ReportDtos.DoctorVisits;
import com.medconnect.report.ReportDtos.FollowUps;
import com.medconnect.report.ReportDtos.Messaging;
import com.medconnect.report.ReportDtos.MonthlySummary;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Plain SQL, so the tenant filter does not apply: every query names clinic_id through VISITS. */
@Component
@RequiredArgsConstructor
public class ReportQueries {
    private static final String CLINIC_VISITS = """
            v.clinic_id = :clinicId AND v.status = 'COMPLETED' AND v.visit_date >= :from AND v.visit_date < :to""";
    private static final String DOCTOR_VISITS = CLINIC_VISITS + " AND v.doctor_id = :doctorId";

    private static final String DIAGNOSES = """
            SELECT coalesce(d.name, vd.free_text) AS name, count(DISTINCT v.id) AS count
            FROM visit v JOIN visit_diagnosis vd ON vd.visit_id = v.id
            LEFT JOIN disease_master d ON d.id = vd.disease_id
            WHERE %s GROUP BY 1 ORDER BY count DESC, name""";

    private final NamedParameterJdbcTemplate jdbc;

    private record Totals(long visits, long patients, long followUps, long days, BigDecimal fees) {}

    @Transactional(readOnly = true)
    public MonthlySummary monthly(UUID clinicId, UUID doctorId, YearMonth month, ZoneId zone) {
        var params = params(clinicId, month.atDay(1), month.plusMonths(1).atDay(1), zone).addValue("doctorId", doctorId);
        var previous = params(clinicId, month.minusMonths(1).atDay(1), month.atDay(1), zone)
                .addValue("doctorId", doctorId);

        Totals t = jdbc.queryForObject("""
                SELECT count(*), count(DISTINCT v.patient_id), count(*) FILTER (WHERE v.visit_type = 'FOLLOW_UP'),
                       count(DISTINCT (v.visit_date AT TIME ZONE :zone)::date), coalesce(sum(v.consultation_fee), 0)
                FROM visit v WHERE\s""" + DOCTOR_VISITS, params, (rs, i) -> new Totals(rs.getLong(1), rs.getLong(2),
                rs.getLong(3), rs.getLong(4), rs.getBigDecimal(5)));

        Long newPatients = jdbc.queryForObject("""
                SELECT count(DISTINCT v.patient_id) FROM visit v WHERE %s AND NOT EXISTS (
                    SELECT 1 FROM visit e WHERE e.clinic_id = v.clinic_id AND e.patient_id = v.patient_id
                      AND e.status = 'COMPLETED' AND e.visit_date < :from)
                """.formatted(DOCTOR_VISITS), params, Long.class);

        String busiest = jdbc.queryForList("""
                SELECT trim(to_char(v.visit_date AT TIME ZONE :zone, 'Day')) FROM visit v WHERE %s
                GROUP BY 1 ORDER BY count(*) DESC, 1 LIMIT 1
                """.formatted(DOCTOR_VISITS), params, String.class).stream().findFirst().orElse(null);

        List<Count> diagnoses = counts(DIAGNOSES.formatted(DOCTOR_VISITS), params);
        long allDiagnoses = diagnoses.stream().mapToLong(Count::count).sum();
        Map<String, Long> before = counts(DIAGNOSES.formatted(DOCTOR_VISITS), previous).stream()
                .collect(Collectors.toMap(Count::name, Count::count));
        List<DiagnosisCount> topDiagnoses = diagnoses.stream().limit(10).map(d -> new DiagnosisCount(d.name(),
                d.count(), percent(d.count(), allDiagnoses), before.getOrDefault(d.name(), 0L))).toList();

        List<Count> medicines = counts("""
                SELECT pi.medicine_name AS name, count(DISTINCT p.id) AS count
                FROM visit v JOIN prescription p ON p.visit_id = v.id AND p.status IN ('ACTIVE', 'COMPLETED')
                JOIN prescription_item pi ON pi.prescription_id = p.id
                WHERE %s GROUP BY 1 ORDER BY count DESC, name LIMIT 10
                """.formatted(DOCTOR_VISITS), params);

        List<Count> ageBands = counts("""
                SELECT CASE WHEN age IS NULL THEN 'Unknown' WHEN age < 5 THEN '0-4' WHEN age < 18 THEN '05-17'
                            WHEN age < 40 THEN '18-39' WHEN age < 60 THEN '40-59' ELSE '60+' END AS name,
                       count(*) AS count
                FROM (SELECT DISTINCT p.id, date_part('year', age(:monthStart, p.date_of_birth)) AS age
                      FROM visit v JOIN patient p ON p.id = v.patient_id WHERE %s) a
                GROUP BY 1 ORDER BY 1
                """.formatted(DOCTOR_VISITS), params.addValue("monthStart", month.atDay(1)));

        List<Count> genders = counts("""
                SELECT coalesce(p.gender, 'UNKNOWN') AS name, count(DISTINCT p.id) AS count
                FROM visit v JOIN patient p ON p.id = v.patient_id WHERE %s GROUP BY 1 ORDER BY 1
                """.formatted(DOCTOR_VISITS), params);

        return new MonthlySummary(month.toString(), t.visits(), t.patients(), newPatients,
                t.patients() - newPatients, t.followUps(), t.days() == 0 ? 0 : round((double) t.visits() / t.days()),
                busiest, topDiagnoses, medicines,
                ageBands.stream().map(b -> new Count(b.name().replace("05-", "5-"), b.count())).toList(), genders,
                followUps(params), messaging(params, true), t.fees());
    }

    @Transactional(readOnly = true)
    public ClinicSummary clinic(UUID clinicId, LocalDate from, LocalDate to, ZoneId zone) {
        var params = params(clinicId, from, to.plusDays(1), zone);
        Totals t = jdbc.queryForObject("""
                SELECT count(*), count(DISTINCT v.patient_id), coalesce(sum(v.consultation_fee), 0)
                FROM visit v WHERE\s""" + CLINIC_VISITS, params,
                (rs, i) -> new Totals(rs.getLong(1), rs.getLong(2), 0, 0, rs.getBigDecimal(3)));
        List<DoctorVisits> doctors = jdbc.query("""
                SELECT d.id, u.full_name, count(*), count(DISTINCT v.patient_id), coalesce(sum(v.consultation_fee), 0)
                FROM visit v JOIN doctor d ON d.id = v.doctor_id JOIN app_user u ON u.id = d.user_id
                WHERE %s GROUP BY d.id, u.full_name ORDER BY 3 DESC, 2
                """.formatted(CLINIC_VISITS), params, (rs, i) -> new DoctorVisits(rs.getObject(1, UUID.class),
                rs.getString(2), rs.getLong(3), rs.getLong(4), rs.getBigDecimal(5)));
        return new ClinicSummary(from, to, t.visits(), t.patients(), doctors,
                counts(DIAGNOSES.formatted(CLINIC_VISITS) + " LIMIT 10", params), messaging(params, false), t.fees());
    }

    private FollowUps followUps(MapSqlParameterSource params) {
        return jdbc.queryForObject("""
                SELECT count(*),
                       count(*) FILTER (WHERE n.delivered), count(*) FILTER (WHERE n.was_read),
                       count(*) FILTER (WHERE EXISTS (
                           SELECT 1 FROM visit v2 WHERE v2.patient_id = r.patient_id AND v2.clinic_id = r.clinic_id
                             AND v2.status = 'COMPLETED'
                             AND v2.visit_date BETWEEN r.sent_at AND r.sent_at + interval '7 days'))
                FROM reminder r
                CROSS JOIN LATERAL (
                    SELECT coalesce(bool_or(delivered_at IS NOT NULL), FALSE) AS delivered,
                           coalesce(bool_or(read_at IS NOT NULL), FALSE) AS was_read
                    FROM notification WHERE clinic_id = r.clinic_id AND visit_id = r.visit_id
                      AND reference_type = 'REMINDER' AND reference_id = r.id) n
                WHERE r.clinic_id = :clinicId AND r.doctor_id = :doctorId
                  AND r.status IN ('SENT', 'CONFIRMED', 'RESCHEDULE_REQUESTED')
                  AND r.sent_at >= :from AND r.sent_at < :to
                """, params, (rs, i) -> new FollowUps(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
                percent(rs.getLong(4), rs.getLong(1))));
    }

    /** sent counts everything the provider accepted, whatever happened afterwards. */
    private Messaging messaging(MapSqlParameterSource params, boolean ofDoctor) {
        String doctor = ofDoctor ? " AND EXISTS (SELECT 1 FROM visit v WHERE v.id = n.visit_id AND v.doctor_id = :doctorId)" : "";
        return jdbc.queryForObject("""
                SELECT count(*) FILTER (WHERE n.sent_at IS NOT NULL), count(*) FILTER (WHERE n.delivered_at IS NOT NULL),
                       count(*) FILTER (WHERE n.status = 'FAILED'), count(*) FILTER (WHERE n.status = 'SKIPPED')
                FROM notification n
                WHERE n.clinic_id = :clinicId AND n.channel <> 'SMS' AND n.patient_id IS NOT NULL AND n.created_at >= :from AND n.created_at < :to
                """ + doctor, params,
                (rs, i) -> new Messaging(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)));
    }

    private List<Count> counts(String sql, MapSqlParameterSource params) {
        return jdbc.query(sql, params, (rs, i) -> new Count(rs.getString("name"), rs.getLong("count")));
    }

    private static MapSqlParameterSource params(UUID clinicId, LocalDate from, LocalDate toExclusive, ZoneId zone) {
        return new MapSqlParameterSource("clinicId", clinicId).addValue("zone", zone.getId())
                .addValue("from", from.atStartOfDay(zone).toInstant().atOffset(ZoneOffset.UTC))
                .addValue("to", toExclusive.atStartOfDay(zone).toInstant().atOffset(ZoneOffset.UTC));
    }

    private static double percent(long part, long total) {
        return total == 0 ? 0 : round(100.0 * part / total);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
