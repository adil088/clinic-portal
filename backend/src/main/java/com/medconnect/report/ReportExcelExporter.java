package com.medconnect.report;

import com.medconnect.report.ReportDtos.Count;
import com.medconnect.report.ReportDtos.MonthlySummary;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@Component
public class ReportExcelExporter {
    public byte[] export(MonthlySummary s, String doctorName, String clinicName) {
        try (var workbook = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            sheet(workbook, "Summary", List.of("Metric", "Value"), List.of(
                    row("Doctor", "Dr. " + doctorName), row("Clinic", clinicName), row("Month", s.month()),
                    row("Total visits", s.totalVisits()), row("Unique patients", s.uniquePatients()),
                    row("New patients", s.newPatients()), row("Returning patients", s.returningPatients()),
                    row("Follow-up visits", s.followUpVisits()),
                    row("Average visits per working day", s.averageVisitsPerDay()),
                    row("Busiest weekday", s.busiestWeekday() == null ? "-" : s.busiestWeekday()),
                    row("Consultation fees (INR)", s.consultationFees()),
                    row("Reminders sent", s.followUps().reminded()),
                    row("Reminders read", s.followUps().read()),
                    row("Returned within 7 days (%)", s.followUps().returnedPercent()),
                    row("Messages sent", s.messages().sent()),
                    row("Messages delivered (WhatsApp only)", s.messages().delivered()),
                    row("Messages failed", s.messages().failed())));
            sheet(workbook, "Diagnoses", List.of("Diagnosis", "Cases", "Share (%)", "Previous month"),
                    s.topDiagnoses().stream().map(d -> row(d.name(), d.count(), d.sharePercent(),
                            d.previousMonthCount())).toList());
            sheet(workbook, "Medicines", List.of("Medicine", "Prescriptions"), counts(s.topMedicines()));
            sheet(workbook, "Age", List.of("Age band", "Patients"), counts(s.ageBands()));
            sheet(workbook, "Gender", List.of("Gender", "Patients"), counts(s.genders()));
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Object> row(Object... cells) {
        return List.of(cells);
    }

    private static List<List<Object>> counts(List<Count> counts) {
        return counts.stream().map(c -> row(c.name(), c.count())).toList();
    }

    private static void sheet(XSSFWorkbook workbook, String name, List<String> header, List<List<Object>> rows) {
        Sheet sheet = workbook.createSheet(name);
        Font bold = workbook.createFont();
        bold.setBold(true);
        CellStyle headerStyle = workbook.createCellStyle();
        headerStyle.setFont(bold);
        Row head = sheet.createRow(0);
        for (int c = 0; c < header.size(); c++) {
            head.createCell(c).setCellValue(header.get(c));
            head.getCell(c).setCellStyle(headerStyle);
            sheet.setColumnWidth(c, (c == 0 ? 36 : 20) * 256);
        }
        for (int r = 0; r < rows.size(); r++) {
            Row line = sheet.createRow(r + 1);
            for (int c = 0; c < rows.get(r).size(); c++) {
                Object value = rows.get(r).get(c);
                if (value instanceof Number n) line.createCell(c).setCellValue(n.doubleValue());
                else line.createCell(c).setCellValue(value.toString());
            }
        }
        sheet.createFreezePane(0, 1);
    }
}
