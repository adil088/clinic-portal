package com.medconnect.report;

import com.medconnect.common.entity.TenantAwareEntity;
import com.medconnect.report.ReportDtos.MonthlySummary;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "monthly_report")
@Getter
@Setter
public class MonthlyReport extends TenantAwareEntity {
    private UUID doctorId;
    private LocalDate reportMonth;
    @JdbcTypeCode(SqlTypes.JSON)
    private MonthlySummary summary;
    private String pdfKey;
    private String excelKey;
    private Instant generatedAt;
}
