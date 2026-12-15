package com.nextfirst.plm.sourcing.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;

import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocumentLine;
import com.nextfirst.plm.supplier.entity.Supplier;

@Component
public class PurchaseOrderPdfGenerator {
    private static final float PAGE_WIDTH = PDRectangle.LETTER.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.LETTER.getHeight();
    private static final float LEFT = 41;
    private static final float RIGHT = PAGE_WIDTH - LEFT;
    private static final float TABLE_LEFT = 43.3f;
    private static final float TABLE_RIGHT = 568.6f;
    private static final float TABLE_WIDTH = TABLE_RIGHT - TABLE_LEFT;
    private static final float TABLE_BOTTOM = 18.7f;
    private static final float TABLE_BODY_BOTTOM = PAGE_HEIGHT - 640.9f;
    private static final float LINE_WIDTH = 0.55f;
    private static final float LINE_HEIGHT = 36;
    private static final float[] COLUMN_WIDTHS = {
        20.5f, 57.4f, 46.8f, 89.5f, 45.7f, 41.4f, 25.8f, 46.8f, 36.4f, 46.8f, 68.2f
    };
    private static final String[] HEADERS = {
        "S. No.", "Indent No.", "Item Code", "Material Description", "HSN/SAC",
        "Due on", "UOM", "Project Name", "Qty", "Unit Rate", "Amount"
    };
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("d-MMM-yy", Locale.ENGLISH);
    private static final DateTimeFormatter DUE_DATE_FORMAT = DateTimeFormatter.ofPattern("d-M-yyyy", Locale.ENGLISH);

    public byte[] generate(PurchaseOrderDocument document) {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.LETTER);
            pdf.addPage(page);
            PDPageContentStream stream = new PDPageContentStream(pdf, page);
            float y = drawFirstPageHeader(stream, pdf, document);
            y = drawTableHeader(stream, y);

            int pageNumber = 1;
            int lineNumber = 0;
            List<PurchaseOrderDocumentLine> lines = document.getLines();
            for (int index = 0; index < lines.size(); index++) {
                if (y - LINE_HEIGHT < TABLE_BODY_BOTTOM) {
                    stream.close();
                    page = new PDPage(PDRectangle.LETTER);
                    pdf.addPage(page);
                    pageNumber++;
                    stream = new PDPageContentStream(pdf, page);
                    drawPageBorder(stream);
                    y = drawContinuationHeader(stream, document, pageNumber);
                    y = drawTableHeader(stream, y);
                }
                lineNumber++;
                float rowHeight = index == lines.size() - 1
                        ? Math.max(LINE_HEIGHT, y - TABLE_BODY_BOTTOM)
                        : LINE_HEIGHT;
                y = drawLine(stream, y, rowHeight, lineNumber, lines.get(index), document);
            }
            if (lines.isEmpty()) {
                y = drawEmptyTableBody(stream, y);
            }

            drawTotalsAndTerms(stream, y, document);
            stream.close();
            pdf.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to generate the purchase order PDF", exception);
        }
    }

    private float drawFirstPageHeader(
            PDPageContentStream stream, PDDocument pdf, PurchaseOrderDocument document) throws IOException {
        drawPageBorder(stream);
        float top = PAGE_HEIGHT - 33.3f;
        try (InputStream logoStream = getClass().getResourceAsStream("/static/nextfirst-logo.png")) {
            if (logoStream == null) {
                throw new IOException("The NextFirst purchase order logo is missing.");
            }
            PDImageXObject logo = PDImageXObject.createFromByteArray(pdf, logoStream.readAllBytes(), "NextFirst logo");
            stream.drawImage(logo, TABLE_LEFT + 2, top - 6, 38, 13);
        }

        float invoiceLabelX = TABLE_LEFT + 43.2f;
        float invoiceTextX = TABLE_LEFT + 82.9f;
        drawText(stream, "Invoice To:", invoiceLabelX, top - 2, 9, PDType1Font.HELVETICA);
        List<String> invoiceLines = new ArrayList<>();
        for (String line : PurchaseOrderCompanyDetails.INVOICE_TO.split("\\R")) {
            invoiceLines.addAll(wrap(line, 106));
        }
        float invoiceY = top - 14;
        for (int i = 0; i < invoiceLines.size(); i++) {
            drawText(stream, invoiceLines.get(i), invoiceTextX, invoiceY,
                    i == 0 ? 12 : 8.5f, i == 0 ? PDType1Font.HELVETICA_BOLD : PDType1Font.HELVETICA);
            invoiceY -= 9.5f;
        }
        drawText(stream, "Page - 1", RIGHT - 40, top - 2, 9, PDType1Font.HELVETICA_BOLD);

        float titleTop = PAGE_HEIGHT - 108.1f;
        drawLine(stream, TABLE_LEFT, titleTop, TABLE_RIGHT, titleTop);
        drawCentered(stream, "PURCHASE ORDER / WORK ORDER", titleTop - 10, 11.2f, PDType1Font.HELVETICA_BOLD);
        float titleBottom = titleTop - 13.3f;
        drawLine(stream, TABLE_LEFT, titleBottom, TABLE_RIGHT, titleBottom);

        float separatorX = TABLE_LEFT + TABLE_WIDTH / 2 - 0.35f;
        float detailsY = titleBottom - 7.8f;
        Supplier supplier = document.getSupplier();
        drawText(stream, "Supplier:", LEFT + 5, detailsY, 8, PDType1Font.HELVETICA);
        detailsY -= 10.6f;
        drawText(stream, safe(supplier.getName()), LEFT + 5, detailsY, 10, PDType1Font.HELVETICA_BOLD);
        detailsY -= 10.7f;
        for (String addressLine : safe(supplier.getAddress()).split("\\R")) {
            for (String line : wrap(addressLine, 50)) {
                drawText(stream, line, LEFT + 5, detailsY, 8.5f, PDType1Font.HELVETICA);
                detailsY -= 10.7f;
            }
        }
        drawText(stream, "Ph.NO:" + safe(supplier.getPhone()), LEFT + 5, detailsY, 8.5f, PDType1Font.HELVETICA);
        detailsY -= 10.7f;
        drawText(stream, "Ph. No.: Mobile: " + safe(supplier.getMobile()),
                LEFT + 5, detailsY, 8.5f, PDType1Font.HELVETICA);
        detailsY -= 10.7f;
        drawText(stream, "Email: " + safe(supplier.getEmail()), LEFT + 5, detailsY, 8.5f, PDType1Font.HELVETICA);
        detailsY -= 10.7f;
        drawText(stream, "GSTIN/UIN: " + safe(document.getSupplierGstin()),
                LEFT + 5, detailsY, 8.5f, PDType1Font.HELVETICA);

        detailsY -= 10.4f;
        drawLine(stream, TABLE_LEFT, detailsY + 5.2f, separatorX, detailsY + 5.2f);
        detailsY -= 5.2f;
        drawText(stream, "Despatch To:", LEFT + 5, detailsY, 8, PDType1Font.HELVETICA);
        String[] dispatchLines = PurchaseOrderCompanyDetails.DISPATCH_TO.split("\\R");
        detailsY -= 10.6f;
        for (String line : wrap(dispatchLines[0], 54)) {
            drawText(stream, line, LEFT + 5, detailsY,
                    10, PDType1Font.HELVETICA_BOLD);
            detailsY -= 10.7f;
        }
        for (int i = 1; i < dispatchLines.length; i++) {
            for (String line : wrap(dispatchLines[i], 54)) {
                drawText(stream, line, LEFT + 5, detailsY, 9, PDType1Font.HELVETICA);
                detailsY -= 10.7f;
            }
        }
        float orderY = titleBottom - 10.5f;
        orderY = drawOrderField(stream, "Order No.", document.getPoNumber(), separatorX + 2.7f, orderY, separatorX);
        orderY = drawOrderField(stream, "Order Date", document.getOrderDate().format(DATE_FORMAT), separatorX + 2.7f, orderY, separatorX);
        orderY = drawOrderField(stream, "Quotation No.", blankDash(document.getQuotationReference()), separatorX + 2.7f, orderY, separatorX);
        orderY = drawOrderField(stream, "Payment Terms", blankDash(document.getPaymentTerms()), separatorX + 2.7f, orderY, separatorX);
        orderY = drawOrderField(stream, "Despatch Thru", blankDash(document.getDispatchThrough()), separatorX + 2.7f, orderY, separatorX);
        float deliveryTermsX = separatorX + 2.7f;
        drawText(stream, "Delivery Terms:", deliveryTermsX, orderY, 9, PDType1Font.HELVETICA);
        drawText(stream, blankDash(document.getDeliveryTerms()), deliveryTermsX, orderY - 10.3f,
                9, PDType1Font.HELVETICA_BOLD);
        orderY -= 22.3f;
        float detailsBottom = Math.min(Math.min(detailsY + 2.5f, orderY), PAGE_HEIGHT - 291.7f);
        drawLine(stream, separatorX, titleBottom, separatorX, detailsBottom);
        drawLine(stream, TABLE_LEFT, detailsBottom, TABLE_RIGHT, detailsBottom);

        drawText(stream,
                "Please arrange to supply the following materials subject to the terms and conditions mentioned below:-",
                LEFT + 5, detailsBottom - 8.2f, 8, PDType1Font.HELVETICA);
        return detailsBottom - 11.2f;
    }

    private float drawContinuationHeader(PDPageContentStream stream, PurchaseOrderDocument document, int pageNumber)
            throws IOException {
        float y = PAGE_HEIGHT - 31;
        drawPageBorder(stream);
        drawText(stream, "PURCHASE ORDER / WORK ORDER  -  " + document.getPoNumber(),
                LEFT, y, 10, PDType1Font.HELVETICA_BOLD);
        drawText(stream, "Page - " + pageNumber, RIGHT - 45, y, 9, PDType1Font.HELVETICA_BOLD);
        drawLine(stream, TABLE_LEFT, y - 10, TABLE_RIGHT, y - 10);
        return y - 22;
    }

    private float drawTableHeader(PDPageContentStream stream, float y) throws IOException {
        float rowHeight = 20.3f;
        drawLine(stream, TABLE_LEFT, y, TABLE_RIGHT, y);
        drawLine(stream, TABLE_LEFT, y - rowHeight, TABLE_RIGHT, y - rowHeight);
        float x = TABLE_LEFT;
        for (int i = 0; i < HEADERS.length; i++) {
            float columnWidth = columnWidth(i);
            if (i == 7) {
                drawCenteredInCell(stream, "Project", x, y - 7.7f, columnWidth,
                        8.5f, PDType1Font.HELVETICA_BOLD);
                drawCenteredInCell(stream, "Name", x, y - 17.9f, columnWidth,
                        8.5f, PDType1Font.HELVETICA_BOLD);
            } else if (i >= 8) {
                drawRightFittedText(stream, HEADERS[i], x + columnWidth - 2.7f, y - 7.7f,
                        columnWidth - 5.4f, 8.5f, PDType1Font.HELVETICA_BOLD);
            } else if (i > 0 && i < 8) {
                drawWrappedCentered(stream, HEADERS[i], x + 2.7f, y - 7.7f, columnWidth - 5.4f,
                        8.5f, 10.2f, PDType1Font.HELVETICA_BOLD);
            } else {
                drawWrapped(stream, HEADERS[i], x + 2.7f, y - 7.7f, columnWidth - 5.4f,
                        8.5f, 10.2f, PDType1Font.HELVETICA_BOLD);
            }
            x += columnWidth;
            drawLine(stream, x, y, x, y - rowHeight);
        }
        drawLine(stream, TABLE_LEFT, y, TABLE_LEFT, y - rowHeight);
        return y - rowHeight;
    }

    private float drawLine(
            PDPageContentStream stream, float y, float height, int lineNumber,
            PurchaseOrderDocumentLine line, PurchaseOrderDocument document) throws IOException {
        float bottom = y - height;
        float x = TABLE_LEFT;
        String[] values = {
            String.valueOf(lineNumber),
            "",
            line.getPartNumber(),
            line.getPartName(),
            blankDash(line.getHsnSac()),
            document.getDueDate() == null ? "" : document.getDueDate().format(DUE_DATE_FORMAT),
            document.getUnitOfMeasure(),
            line.getProjectName(),
            quantity(line.getQuantity()),
            money(line.getUnitPrice()),
            money(line.getAmount())
        };
        for (int i = 0; i < values.length; i++) {
            float columnWidth = columnWidth(i);
            float cellWidth = columnWidth - 5.4f;
            if (i == 2 || i == 5) {
                drawCenteredFittedText(stream, values[i], x + 2.7f, y - 8, cellWidth, 8,
                        PDType1Font.HELVETICA);
            } else {
                float fontSize = switch (i) {
                    case 4, 6, 7, 8, 9, 10 -> 9;
                    case 3 -> 8.5f;
                    default -> 8;
                };
                if (i >= 8 && i <= 10) {
                    drawRightFittedText(stream, values[i], x + columnWidth - 2.7f, y - 8,
                            cellWidth, fontSize, PDType1Font.HELVETICA);
                } else if (i != 0) {
                    drawWrappedCentered(stream, values[i], x + 2.7f, y - 8, cellWidth,
                            fontSize, 8, PDType1Font.HELVETICA);
                } else {
                    drawWrapped(stream, values[i], x + 2.7f, y - 8, cellWidth,
                            fontSize, 8, PDType1Font.HELVETICA);
                }
            }
            x += columnWidth;
            drawLine(stream, x, y, x, bottom);
        }
        drawLine(stream, TABLE_LEFT, bottom, TABLE_RIGHT, bottom);
        drawLine(stream, TABLE_LEFT, y, TABLE_LEFT, bottom);
        return bottom;
    }

    private float drawEmptyTableBody(PDPageContentStream stream, float y) throws IOException {
        float x = TABLE_LEFT;
        for (int i = 0; i < HEADERS.length; i++) {
            x += columnWidth(i);
            drawLine(stream, x, y, x, TABLE_BODY_BOTTOM);
        }
        drawLine(stream, TABLE_LEFT, TABLE_BODY_BOTTOM, TABLE_RIGHT, TABLE_BODY_BOTTOM);
        return TABLE_BODY_BOTTOM;
    }

    private void drawTotalsAndTerms(PDPageContentStream stream, float y, PurchaseOrderDocument document)
            throws IOException {
        float totalLabelX = TABLE_LEFT + 102.3f;
        float textLeft = TABLE_LEFT + 2.7f;
        drawText(stream, "Total Basic Amount:", totalLabelX, y - 8, 9, PDType1Font.HELVETICA_BOLD);
        drawRightText(stream, money(document.getTotalAmount()), RIGHT - 5, y - 8, 9, PDType1Font.HELVETICA_BOLD);
        drawLine(stream, TABLE_LEFT, y - 19.8f, TABLE_RIGHT, y - 19.8f);
        drawText(stream, "Total Amount:", totalLabelX, y - 30, 12, PDType1Font.HELVETICA_BOLD);
        drawRightText(stream, money(document.getTotalAmount()), RIGHT - 5, y - 30, 12, PDType1Font.HELVETICA_BOLD);
        drawLine(stream, TABLE_LEFT, y - 33.1f, TABLE_RIGHT, y - 33.1f);
        drawText(stream, "Total in Words: INR " + amountInWords(document.getTotalAmount()) + " Only.",
                textLeft, y - 41.9f, 9.8f, PDType1Font.HELVETICA_BOLD);
        drawLine(stream, TABLE_LEFT, y - 44.5f, TABLE_RIGHT, y - 44.5f);
        drawText(stream, "Terms & Conditions:", textLeft, y - 52.3f, 9, PDType1Font.HELVETICA_BOLD);
        String terms = blankDash(document.getTermsAndConditions());
        List<String> termLines = new ArrayList<>();
        for (String line : terms.split("\\R")) {
            termLines.addAll(wrap(line, 84));
        }
        float termY = y - 62.3f;
        for (String line : termLines) {
            if (line.isBlank()) {
                termY -= 11;
            } else {
                drawText(stream, line, textLeft, termY, 9, PDType1Font.HELVETICA);
                termY -= 8;
            }
        }
        float noteTop = termY + 5.8f;
        float noteBottom = noteTop - 39;
        drawLine(stream, TABLE_LEFT, noteTop, TABLE_RIGHT, noteTop);
        drawText(stream, "NOTE:", textLeft, noteTop - 8.7f, 9.9f, PDType1Font.HELVETICA);
        drawRightText(stream, "For Nextfirst Engineering Technologies PVT LTD",
                TABLE_RIGHT - 4.4f, noteTop - 8.7f, 8.9f, PDType1Font.HELVETICA_BOLD);
        drawLine(stream, TABLE_LEFT, noteBottom, TABLE_RIGHT, noteBottom);

        drawRightText(stream, "Authorized Signatory",
                TABLE_RIGHT - 2.3f, noteBottom + 2.6f, 9.8f, PDType1Font.HELVETICA_BOLD);

        drawCentered(stream, "This is a Computer Generated PO, Hence Signature is not required.",
                TABLE_BOTTOM + 2.4f, 8.35f, PDType1Font.HELVETICA);
    }

    private void drawPageBorder(PDPageContentStream stream) throws IOException {
        stream.setLineWidth(LINE_WIDTH);
        stream.addRect(TABLE_LEFT, TABLE_BOTTOM, TABLE_WIDTH, PAGE_HEIGHT - 2 * TABLE_BOTTOM);
        stream.stroke();
    }

    private float drawOrderField(
            PDPageContentStream stream, String label, String value, float x, float y, float separatorX)
            throws IOException {
        drawText(stream, label, x, y, 9, PDType1Font.HELVETICA);
        drawText(stream, ":", separatorX + 78.2f, y, 9, PDType1Font.HELVETICA);
        List<String> lines = wrap(value, 34);
        for (int i = 0; i < lines.size(); i++) {
            drawText(stream, lines.get(i), x + 84.1f, y - i * 8, 9, PDType1Font.HELVETICA_BOLD);
        }
        float rowHeight = Math.max(12.3f, lines.size() * 8 + 2);
        drawLine(stream, separatorX, y - 2.5f, TABLE_RIGHT, y - 2.5f);
        return y - rowHeight;
    }

    private float columnWidth(int index) {
        if (index < COLUMN_WIDTHS.length - 1) {
            return COLUMN_WIDTHS[index];
        }
        float precedingWidths = 0;
        for (int i = 0; i < index; i++) {
            precedingWidths += COLUMN_WIDTHS[i];
        }
        return TABLE_WIDTH - precedingWidths;
    }

    private void drawWrapped(
            PDPageContentStream stream, String text, float x, float y, float width, float fontSize, float leading,
            PDFont font) throws IOException {
        List<String> lines = wrapToWidth(text, width, font, fontSize);
        for (int i = 0; i < Math.min(lines.size(), 4); i++) {
            drawText(stream, lines.get(i), x, y - i * leading, fontSize, font);
        }
    }

    private void drawWrappedCentered(
            PDPageContentStream stream, String text, float x, float y, float width, float fontSize, float leading,
            PDFont font) throws IOException {
        List<String> lines = wrapToWidth(text, width, font, fontSize);
        for (int i = 0; i < Math.min(lines.size(), 4); i++) {
            drawCenteredInCell(stream, lines.get(i), x, y - i * leading, width, fontSize, font);
        }
    }

    private void drawCenteredInCell(
            PDPageContentStream stream, String text, float x, float y, float width, float fontSize, PDFont font)
            throws IOException {
        float textWidth = font.getStringWidth(safe(text)) / 1000 * fontSize;
        drawText(stream, text, x + (width - textWidth) / 2, y, fontSize, font);
    }

    private void drawCenteredFittedText(
            PDPageContentStream stream, String text, float x, float y, float width, float fontSize, PDFont font)
            throws IOException {
        float textWidth = font.getStringWidth(safe(text)) / 1000 * fontSize;
        float renderedWidth = Math.min(textWidth, width);
        float horizontalScale = textWidth <= width || textWidth == 0 ? 100 : width / textWidth * 100;
        drawText(stream, text, x + (width - renderedWidth) / 2, y, fontSize, font, horizontalScale);
    }

    private void drawFittedText(
            PDPageContentStream stream, String text, float x, float y, float width, float fontSize, PDFont font)
            throws IOException {
        float textWidth = font.getStringWidth(safe(text)) / 1000 * fontSize;
        float horizontalScale = textWidth <= width ? 100 : width / textWidth * 100;
        drawText(stream, text, x, y, fontSize, font, horizontalScale);
    }

    private void drawRightFittedText(
            PDPageContentStream stream, String text, float rightX, float y, float width, float fontSize, PDFont font)
            throws IOException {
        float textWidth = font.getStringWidth(safe(text)) / 1000 * fontSize;
        float renderedWidth = Math.min(textWidth, width);
        float horizontalScale = textWidth <= width || textWidth == 0 ? 100 : width / textWidth * 100;
        drawText(stream, text, rightX - renderedWidth, y, fontSize, font, horizontalScale);
    }

    private List<String> wrapToWidth(String value, float width, PDFont font, float fontSize) throws IOException {
        List<String> result = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : safe(value).split("\\s+")) {
            if (word.isEmpty()) {
                continue;
            }
            if (line.length() > 0) {
                String candidate = line + " " + word;
                if (textWidth(candidate, font, fontSize) <= width) {
                    line.append(' ').append(word);
                    continue;
                }
                result.add(line.toString());
                line.setLength(0);
            }
            if (textWidth(word, font, fontSize) <= width) {
                line.append(word);
                continue;
            }
            StringBuilder segment = new StringBuilder();
            for (char character : word.toCharArray()) {
                String candidate = segment.toString() + character;
                if (segment.length() > 0 && textWidth(candidate, font, fontSize) > width) {
                    result.add(segment.toString());
                    segment.setLength(0);
                }
                segment.append(character);
            }
            line.append(segment);
        }
        if (line.length() > 0) {
            result.add(line.toString());
        }
        return result.isEmpty() ? List.of("") : result;
    }

    private float textWidth(String value, PDFont font, float fontSize) throws IOException {
        return font.getStringWidth(value) / 1000 * fontSize;
    }

    private void drawMultiline(
            PDPageContentStream stream, String value, float x, float y, float fontSize, float leading, int maxLines)
            throws IOException {
        List<String> lines = new ArrayList<>();
        for (String sourceLine : safe(value).split("\\R")) {
            lines.addAll(wrap(sourceLine, 100));
        }
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
            drawText(stream, lines.get(i), x, y - i * leading, fontSize, PDType1Font.HELVETICA);
        }
    }

    private void drawText(PDPageContentStream stream, String value, float x, float y, float size, PDFont font)
            throws IOException {
        drawText(stream, value, x, y, size, font, 100);
    }

    private void drawText(
            PDPageContentStream stream, String value, float x, float y, float size, PDFont font,
            float horizontalScaling) throws IOException {
        stream.beginText();
        stream.setFont(font, size);
        stream.setHorizontalScaling(horizontalScaling);
        stream.newLineAtOffset(x, y);
        stream.showText(safe(value));
        stream.endText();
    }

    private void drawCentered(PDPageContentStream stream, String value, float y, float size, PDFont font)
            throws IOException {
        float width = font.getStringWidth(safe(value)) / 1000 * size;
        drawText(stream, value, (PAGE_WIDTH - width) / 2, y, size, font);
    }

    private void drawRightText(PDPageContentStream stream, String value, float x, float y, float size, PDFont font)
            throws IOException {
        float width = font.getStringWidth(safe(value)) / 1000 * size;
        drawText(stream, value, x - width, y, size, font);
    }

    private void drawLine(PDPageContentStream stream, float x1, float y1, float x2, float y2) throws IOException {
        stream.setLineWidth(LINE_WIDTH);
        stream.moveTo(x1, y1);
        stream.lineTo(x2, y2);
        stream.stroke();
    }

    private String money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String quantity(BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        return normalized.scale() < 1 ? normalized.setScale(1).toPlainString() : normalized.toPlainString();
    }

    private String blankDash(String value) {
        return value == null || value.isBlank() ? "" : value;
    }

    private List<String> wrap(String value, int maxChars) {
        List<String> result = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String sourceWord : safe(value).split("\\s+")) {
            if (sourceWord.isEmpty()) {
                continue;
            }
            String word = sourceWord;
            while (word.length() > maxChars) {
                if (line.length() > 0) {
                    result.add(line.toString());
                    line.setLength(0);
                }
                int splitAt = word.lastIndexOf('-', maxChars - 1);
                if (splitAt < maxChars / 2) {
                    splitAt = maxChars;
                } else {
                    splitAt++;
                }
                result.add(word.substring(0, splitAt));
                word = word.substring(splitAt);
            }
            if (line.length() > 0 && line.length() + word.length() + 1 > maxChars) {
                result.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        if (line.length() > 0) {
            result.add(line.toString());
        }
        return result.isEmpty() ? List.of("") : result;
    }

    private String amountInWords(BigDecimal amount) {
        BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
        long whole = normalized.longValue();
        int paise = normalized.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        String result = whole == 0 ? "Zero" : words(whole).trim();
        if (paise > 0) {
            result += " and " + words(paise) + " Paise";
        }
        return result;
    }

    private String words(long value) {
        String[] ones = { "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
                "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen",
                "Eighteen", "Nineteen" };
        String[] tens = { "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety" };
        if (value < 20) {
            return ones[(int) value];
        }
        if (value < 100) {
            return tens[(int) value / 10] + (value % 10 == 0 ? "" : " " + words(value % 10));
        }
        if (value < 1000) {
            return words(value / 100) + " Hundred" + (value % 100 == 0 ? "" : " " + words(value % 100));
        }
        if (value < 100000) {
            return words(value / 1000) + " Thousand" + (value % 1000 == 0 ? "" : " " + words(value % 1000));
        }
        if (value < 10000000) {
            return words(value / 100000) + " Lakh" + (value % 100000 == 0 ? "" : " " + words(value % 100000));
        }
        return words(value / 10000000) + " Crore"
                + (value % 10000000 == 0 ? "" : " " + words(value % 10000000));
    }

    private String safe(String value) {
        if (value == null) {
            return "";
        }
        String normalized = new String(value.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.ISO_8859_1);
        return normalized.replaceAll("[^\\x20-\\x7E\\u00A0-\\u00FF\\r\\n]", "?");
    }
}
