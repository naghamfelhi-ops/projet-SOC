package tn.health.rest;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.List;

/** Génération des PDF (OpenPDF) avec un QR code de vérification (ZXing). */
@Service
public class PdfService {

    /**
     * @param entete lignes (libellé, valeur) du bandeau : patient, médecin, date...
     * @param corps  lignes (libellé, valeur) du contenu : médicaments, actes...
     * @param verifUrl adresse encodée dans le QR code
     */
    public byte[] generer(String titre, String code, List<String[]> entete, List<String[]> corps, String verifUrl) {
        try {
            Document doc = new Document(PageSize.A4, 50, 50, 50, 60);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font fTitre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, new Color(13, 148, 136));
            Font fSous = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.GRAY);
            Font fLabel = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
            Font fTexte = FontFactory.getFont(FontFactory.HELVETICA, 11);

            doc.add(new Paragraph("Smart Healthcare - Hôpital connecté", fSous));
            Paragraph t = new Paragraph(titre, fTitre);
            t.setSpacingAfter(4);
            doc.add(t);
            doc.add(new Paragraph("Référence : " + code, fSous));
            doc.add(Chunk.NEWLINE);
            doc.add(tableau(entete, fLabel, fTexte));
            doc.add(tableau(corps, fLabel, fTexte));

            Paragraph sig = new Paragraph("Signature et cachet du médecin / de l'organisme : ______________________", fTexte);
            sig.setSpacingBefore(24);
            sig.setSpacingAfter(24);
            doc.add(sig);

            Image qr = Image.getInstance(qr(verifUrl));
            qr.scaleAbsolute(110, 110);
            doc.add(qr);
            doc.add(new Paragraph("Scannez ce code pour vérifier l'authenticité du document :\n" + verifUrl, fSous));
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Génération du PDF impossible : " + e.getMessage(), e);
        }
    }

    private PdfPTable tableau(List<String[]> lignes, Font fl, Font ft) {
        PdfPTable t = new PdfPTable(new float[]{1f, 2.4f});
        t.setWidthPercentage(100);
        t.setSpacingAfter(12);
        for (String[] r : lignes) {
            PdfPCell a = new PdfPCell(new Phrase(r[0], fl));
            PdfPCell b = new PdfPCell(new Phrase(r[1], ft));
            a.setPadding(6);
            b.setPadding(6);
            a.setBackgroundColor(new Color(241, 245, 249));
            t.addCell(a);
            t.addCell(b);
        }
        return t;
    }

    private byte[] qr(String texte) throws Exception {
        BitMatrix m = new QRCodeWriter().encode(texte, BarcodeFormat.QR_CODE, 220, 220);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(m, "PNG", o);
        return o.toByteArray();
    }
}
