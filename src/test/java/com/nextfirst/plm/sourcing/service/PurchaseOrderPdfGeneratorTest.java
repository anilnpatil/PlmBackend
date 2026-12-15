package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;

import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocumentLine;
import com.nextfirst.plm.supplier.entity.Supplier;

class PurchaseOrderPdfGeneratorTest {
    private final PurchaseOrderPdfGenerator generator = new PurchaseOrderPdfGenerator();

    @Test
    void createsAdditionalPagesForLongPurchaseOrders() throws Exception {
        PurchaseOrderDocument document = sampleDocument();
        IntStream.rangeClosed(1, 18).forEach(index -> {
            PurchaseOrderDocumentLine line = new PurchaseOrderDocumentLine();
            line.setPartNumber("PART-" + index);
            line.setPartName("Assembly component " + index);
            line.setProjectName("600");
            line.setQuantity(BigDecimal.ONE);
            line.setUnitPrice(new BigDecimal("125.00"));
            line.setAmount(new BigDecimal("125.00"));
            document.addLine(line);
        });
        document.setTotalAmount(new BigDecimal("2250.00"));

        byte[] content = generator.generate(document);
        try (PDDocument pdf = PDDocument.load(new ByteArrayInputStream(content))) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(pdf.getNumberOfPages() > 1);
            assertTrue(text.contains("PO-2026-0001"));
            assertTrue(text.contains("PART-18"));
            assertTrue(text.contains("Page - 2"));
            assertTrue(text.contains("Total Amount:"));
        }
    }

    @Test
    void spellsRupeesAndPaiseInTheTotal() throws Exception {
        PurchaseOrderDocument document = sampleDocument();
        PurchaseOrderDocumentLine line = new PurchaseOrderDocumentLine();
        line.setPartNumber("PART-1");
        line.setPartName("Bearing");
        line.setProjectName("600");
        line.setQuantity(BigDecimal.ONE);
        line.setUnitPrice(new BigDecimal("1.25"));
        line.setAmount(new BigDecimal("1.25"));
        document.addLine(line);
        document.setTotalAmount(new BigDecimal("1.25"));

        try (PDDocument pdf = PDDocument.load(new ByteArrayInputStream(generator.generate(document)))) {
            assertTrue(new PDFTextStripper().getText(pdf).contains("One and Twenty Five Paise Only"));
        }
    }

    @Test
    void rendersTheSupplierProfileFixedAddressesAndBrandLogo() throws Exception {
        PurchaseOrderDocument document = sampleDocument();
        document.setDueDate(LocalDate.of(2026, 12, 9));
        PurchaseOrderDocumentLine line = new PurchaseOrderDocumentLine();
        line.setPartNumber("600-10300-04-A");
        line.setPartName("Stopper Block (600-10300-04-A)");
        line.setProjectName("600");
        line.setQuantity(new BigDecimal("1.000"));
        line.setUnitPrice(new BigDecimal("350.00"));
        line.setAmount(new BigDecimal("350.00"));
        document.addLine(line);
        document.setTotalAmount(new BigDecimal("350.00"));

        try (PDDocument pdf = PDDocument.load(new ByteArrayInputStream(generator.generate(document)))) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Nextfirst Engineering Technologies PVT LTD"));
            assertTrue(text.contains("Sri Lakshmi Steels and Alloys"));
            assertTrue(text.contains("Ph.NO:9448524819"));
            assertTrue(text.contains("Ph. No.: Mobile: 9988776655"));
            assertTrue(text.contains("GSTIN/UIN: 29ABXFS5805M1Z5"));
            assertTrue(text.contains("Peenya"));
            assertTrue(text.contains("Industrial Area,Bangalore-560058"));
            assertTrue(!text.contains("Peenya?Industrial"));
            assertTrue(text.contains("9-12-2026"));
            assertTrue(text.contains("1.0"));
            assertTrue(!text.contains("Despatch Thru: ?"));
            assertTrue(pdf.getPage(0).getResources().getXObjectNames().iterator().hasNext());
        }
    }

    @Test
    void matchesReferencePanelTableAndFooterLayout() throws Exception {
        PurchaseOrderDocument document = sampleDocument();
        document.setDueDate(LocalDate.of(2026, 12, 23));
        PurchaseOrderDocumentLine line = new PurchaseOrderDocumentLine();
        line.setPartNumber("PART-1");
        line.setPartName("Bearing");
        line.setHsnSac("1234");
        line.setProjectName("P-600");
        line.setQuantity(new BigDecimal("12.5"));
        line.setUnitPrice(new BigDecimal("123.45"));
        line.setAmount(new BigDecimal("1543.13"));
        document.addLine(line);
        document.setTotalAmount(new BigDecimal("1543.13"));

        try (PDDocument pdf = PDDocument.load(new ByteArrayInputStream(generator.generate(document)))) {
            assertEquals(PDRectangle.LETTER.getWidth(), pdf.getPage(0).getMediaBox().getWidth(), 0.1);
            assertEquals(PDRectangle.LETTER.getHeight(), pdf.getPage(0).getMediaBox().getHeight(), 0.1);
            PositionedTextStripper stripper = new PositionedTextStripper();
            stripper.getText(pdf);

            assertEquals(450.9f, rightEdge(stripper.find("Qty")), 0.1f);
            assertEquals(497.7f, rightEdge(stripper.find("Unit Rate")), 0.1f);
            assertEquals(565.9f, rightEdge(stripper.find("Amount")), 0.1f);
            stripper.find("23-12-2026");
            assertEquals(450.9f, rightEdge(stripper.find("12.5")), 0.1f);
            assertEquals(497.7f, rightEdge(stripper.find("123.45")), 0.1f);
            assertEquals(565.9f, rightEdge(stripper.find("1543.13")), 0.1f);
            assertEquals(92.5f, center(stripper.find("Indent No.")), 0.1f);
            assertEquals(212.75f, center(stripper.find("Material Description")), 0.1f);
            assertEquals(144.6f, center(stripper.find("PART-1")), 0.1f);
            assertEquals(212.75f, center(stripper.find("Bearing")), 0.1f);
            assertEquals(280.35f, center(stripper.find("1234")), 0.1f);
            assertEquals(323.9f, center(stripper.find("23-12-2026")), 0.1f);
            assertEquals(357.5f, center(stripper.find("NOS")), 0.1f);
            assertEquals(393.8f, center(stripper.find("P-600")), 0.1f);
            PositionedText projectHeader = stripper.find("Project");
            PositionedText projectNameHeader = stripper.find("Name");
            assertEquals(393.8f, center(projectHeader), 0.1f);
            assertEquals(393.8f, center(projectNameHeader), 0.1f);
            assertEquals(10.2f, projectNameHeader.y - projectHeader.y, 0.1f);
            PositionedText invoiceEmail = stripper.find("Email: info@nextfirst.com");
            PositionedText invoiceGstin = stripper.find("GSTIN/UIN: 29AABCN9699J1ZI");
            assertEquals(9.5f, invoiceGstin.y - invoiceEmail.y, 0.1f);

            PositionedText deliveryTerms = stripper.find("Delivery Terms:");
            PositionedText deliveryTermsValue = stripper.find("Ex-Works");
            assertTrue(deliveryTerms.x > PDRectangle.LETTER.getWidth() / 2);
            assertEquals(deliveryTerms.x, deliveryTermsValue.x, 0.1f);
            assertEquals(10.3f, deliveryTermsValue.y - deliveryTerms.y, 0.1f);
            PositionedText dispatchCompany = stripper.find("PVT LTD 2023-24");
            assertTrue(dispatchCompany.x + dispatchCompany.width <= PDRectangle.LETTER.getWidth() / 2);
            assertTrue(stripper.find("Material Description").width > 75);

            float supplierGstinY = stripper.find("GSTIN/UIN: 29ABXFS5805M1Z5").y;
            float dispatchLabelY = stripper.find("Despatch To:").y;
            assertTrue(dispatchLabelY > supplierGstinY);
            assertTrue(dispatchLabelY - supplierGstinY < 20);

            float dueDateY = stripper.find("23-12-2026").y;
            float totalBasicAmountY = stripper.find("Total Basic Amount:").y;
            assertTrue(totalBasicAmountY - dueDateY > 300);

            float noteY = stripper.find("NOTE:").y;
            float companyY = stripper.find("For Nextfirst Engineering Technologies PVT LTD").y;
            float signatoryY = stripper.find("Authorized Signatory").y;
            float disclaimerY = stripper.find("This is a Computer Generated PO, Hence Signature is not required.").y;
            assertTrue(Math.abs(noteY - companyY) < 1);
            assertTrue(companyY < signatoryY);
            assertTrue(signatoryY < disclaimerY);
            float signatoryRight = stripper.find("Authorized Signatory").x
                    + stripper.find("Authorized Signatory").width;
            assertTrue(signatoryRight > PDRectangle.LETTER.getWidth() - 50);
            assertTrue(signatoryRight < PDRectangle.LETTER.getWidth() - 40);
        }
    }

    @Test
    void growsTheSupplierAndDispatchPanelForLongerSupplierAddresses() throws Exception {
        PurchaseOrderDocument document = sampleDocument();
        document.getSupplier().setAddress(String.join("\n",
                "Supplier address line 01",
                "Supplier address line 02",
                "Supplier address line 03",
                "Supplier address line 04",
                "Supplier address line 05",
                "Supplier address line 06",
                "Supplier address line 07",
                "Supplier address line 08",
                "Supplier address line 09",
                "Supplier address line 10",
                "Supplier address line 11",
                "Supplier address line 12",
                "Supplier address line 13",
                "Supplier address line 14"));

        float instructionY;
        try (PDDocument pdf = PDDocument.load(new ByteArrayInputStream(generator.generate(document)))) {
            PositionedTextStripper stripper = new PositionedTextStripper();
            stripper.getText(pdf);
            instructionY = stripper.find("Please arrange to supply").y;
        }

        PurchaseOrderDocument shortDocument = sampleDocument();
        try (PDDocument pdf = PDDocument.load(new ByteArrayInputStream(generator.generate(shortDocument)))) {
            PositionedTextStripper stripper = new PositionedTextStripper();
            stripper.getText(pdf);
            assertTrue(instructionY > stripper.find("Please arrange to supply").y + 100);
        }
    }

    private PurchaseOrderDocument sampleDocument() {
        Supplier supplier = new Supplier();
        supplier.setName("Sri Lakshmi Steels and Alloys");
        supplier.setAddress("No V2,Near Sub Register Office 4th Phase Peenya\nIndustrial Area,Bangalore-560058");
        supplier.setPhone("9448524819");
        supplier.setMobile("9988776655");
        supplier.setEmail("accounts@srilakshmisteels.com");
        supplier.setGstin("29ABXFS5805M1Z5");

        Projects project = new Projects();
        project.setProjectNumber("600");
        project.setProjectName("Bearing Housing Assembly");

        PurchaseOrderDocument document = new PurchaseOrderDocument();
        document.setPoNumber("PO-2026-0001");
        document.setProject(project);
        document.setSupplier(supplier);
        document.setSupplierGstin(supplier.getGstin());
        document.setOrderDate(LocalDate.of(2026, 12, 14));
        document.setInvoiceTo("Nextfirst Engineering Technologies PVT LTD");
        document.setDispatchTo("Bearing Housing Assembly, Bangalore");
        document.setPaymentTerms("Before Dispatch");
        document.setDeliveryTerms("Ex-Works");
        document.setUnitOfMeasure("NOS");
        document.setTotalAmount(BigDecimal.ZERO);
        return document;
    }

    private float rightEdge(PositionedText text) {
        return text.x + text.width;
    }

    private float center(PositionedText text) {
        return text.x + text.width / 2;
    }

    private static final class PositionedTextStripper extends PDFTextStripper {
        private final List<PositionedText> lines = new ArrayList<>();

        private PositionedTextStripper() throws IOException {
        }

        @Override
        protected void writeString(String text, List<TextPosition> textPositions) throws IOException {
            if (!textPositions.isEmpty()) {
                float x = textPositions.get(0).getXDirAdj();
                float right = x;
                for (TextPosition position : textPositions) {
                    right = Math.max(right, position.getXDirAdj() + position.getWidthDirAdj());
                }
                lines.add(new PositionedText(text, x, textPositions.get(0).getYDirAdj(), right - x));
            }
            super.writeString(text, textPositions);
        }

        private PositionedText find(String text) {
            return lines.stream()
                    .filter(line -> line.text.contains(text))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("PDF text not found: " + text));
        }
    }

    private static final class PositionedText {
        private final String text;
        private final float x;
        private final float y;
        private final float width;

        private PositionedText(String text, float x, float y, float width) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
        }
    }
}
