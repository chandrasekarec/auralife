package com.auralife.api.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
public class CheckpointReportExportService {
    private final CheckpointAutomationService automation;

    public CheckpointReportExportService(CheckpointAutomationService automation) {
        this.automation = automation;
    }

    public byte[] export(String reportType, String format) {
        List<Map<String,Object>> rows = automation.report(reportType);
        if ("PDF".equalsIgnoreCase(format)) return pdf(reportType,rows);
        if ("XLSX".equalsIgnoreCase(format)) return excel(reportType,rows);
        throw new IllegalArgumentException("Export format must be PDF or XLSX.");
    }

    private byte[] pdf(String reportType,List<Map<String,Object>> rows) {
        try (PDDocument document=new PDDocument(); ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            PDPage page=new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream=new PDPageContentStream(document,page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),14);
                stream.newLineAtOffset(50,800);
                stream.showText("AuraLife - " + reportType.replace('_',' '));
                stream.endText();
                float y=770;
                for(Map<String,Object> row:rows) {
                    if(y<60) break;
                    stream.beginText();
                    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),8);
                    stream.newLineAtOffset(50,y);
                    stream.showText(row.values().stream().map(String::valueOf)
                        .reduce((a,b)->a+" | "+b).orElse(""));
                    stream.endText();
                    y-=14;
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch(IOException exception) {
            throw new IllegalStateException("Could not create PDF report.",exception);
        }
    }

    private byte[] excel(String reportType,List<Map<String,Object>> rows) {
        try (XSSFWorkbook workbook=new XSSFWorkbook(); ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            Sheet sheet=workbook.createSheet(reportType);
            if(rows.isEmpty()) {
                sheet.createRow(0).createCell(0).setCellValue("No records");
            } else {
                Row header=sheet.createRow(0);
                int column=0;
                for(String key:rows.get(0).keySet()) header.createCell(column++).setCellValue(key);
                int rowIndex=1;
                for(Map<String,Object> row:rows) {
                    Row excelRow=sheet.createRow(rowIndex++);
                    int cellIndex=0;
                    for(String key:rows.get(0).keySet()) {
                        Object value=row.get(key);
                        excelRow.createCell(cellIndex++).setCellValue(value == null ? "" : String.valueOf(value));
                    }
                }
            }
            workbook.write(output);
            return output.toByteArray();
        } catch(IOException exception) {
            throw new IllegalStateException("Could not create Excel report.",exception);
        }
    }
}
