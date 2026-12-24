package com.medconnect.prescription.dto;

import com.medconnect.common.validation.Checks.Printable;
import com.medconnect.prescription.entity.MedicineTiming;
import com.medconnect.prescription.entity.Prescription;
import com.medconnect.prescription.entity.PrescriptionItem;
import com.medconnect.prescription.entity.PrescriptionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PrescriptionDtos {
    private PrescriptionDtos() {}

    /** medicineId from the master list, or medicineName as free text. */
    public record ItemInput(Long medicineId, @Size(max = 300) @Printable String medicineName,
                            @Size(max = 50) @Printable String dosage,
                            @NotBlank @Size(max = 20)
                            @Pattern(regexp = "[0-9½¼./]+(-[0-9½¼./]+){1,3}|SOS|OD|BD|TDS|QID|HS|STAT|WEEKLY",
                                    message = "must be like 1-0-1 or a code such as SOS")
                            String frequency,
                            MedicineTiming timing, @NotNull @Min(1) @Max(365) Integer durationDays,
                            @Min(1) @Max(10000) Integer quantity,
                            @Size(max = 300) @Printable String instructions) {}

    public record PrescriptionInput(@Size(max = 30) List<@Valid @NotNull ItemInput> items) {}

    public record ItemResponse(Long medicineId, String medicineName, String dosage, String frequency,
                               MedicineTiming timing, int durationDays, Integer quantity, String instructions) {
        static ItemResponse of(PrescriptionItem i) {
            return new ItemResponse(i.getMedicineId(), i.getMedicineName(), i.getDosage(), i.getFrequency(),
                    i.getTiming(), i.getDurationDays(), i.getQuantity(), i.getInstructions());
        }
    }

    public record PrescriptionResponse(UUID id, LocalDate startDate, LocalDate endDate, PrescriptionStatus status,
                                       boolean revised, List<ItemResponse> items) {
        public static PrescriptionResponse of(Prescription p) {
            return new PrescriptionResponse(p.getId(), p.getStartDate(), p.getEndDate(), p.getStatus(), p.isRevised(),
                    p.getItems().stream().map(ItemResponse::of).toList());
        }
    }

    public record PdfLink(String url, long expiresInSeconds) {}

    public record MedicineRequest(@NotBlank @Size(max = 200) @Printable String brandName,
                                  @Size(max = 200) @Printable String genericName,
                                  @Size(max = 30) @Printable String form, @Size(max = 50) @Printable String strength,
                                  @Size(max = 150) @Printable String manufacturer) {}

    public record MedicineResponse(Long id, String brandName, String genericName, String form, String strength,
                                   boolean custom) {}
}
