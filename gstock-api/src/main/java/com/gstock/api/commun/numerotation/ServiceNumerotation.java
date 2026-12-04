package com.gstock.api.commun.numerotation;

import com.gstock.api.administration.parametrage.ServiceParametre;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-NUM-001 a 005 : compteur verrouille par type et periode, numero attribue a la validation,
 * jamais reattribue, format parametrable. L'UPDATE est dans la transaction de validation :
 * un rollback rend le numero disponible, ce qui est voulu puisqu'il n'a jamais ete emis.
 */
@Service
public class ServiceNumerotation {

    private static final Pattern CHIFFRES = Pattern.compile("N+");

    private final JdbcTemplate jdbc;
    private final ServiceParametre parametres;

    public ServiceNumerotation(JdbcTemplate jdbc, ServiceParametre parametres) {
        this.jdbc = jdbc;
        this.parametres = parametres;
    }

    @Transactional
    public String suivant(String typeDocument) {
        int periode = Year.now(ZoneOffset.UTC).getValue();
        jdbc.update("""
                INSERT INTO compteur_numerotation(type_document, periode, dernier_numero)
                VALUES (?, ?, 0) ON CONFLICT DO NOTHING
                """, typeDocument, periode);
        long dernier = jdbc.queryForObject("""
                SELECT dernier_numero FROM compteur_numerotation
                WHERE type_document = ? AND periode = ? FOR UPDATE
                """, Long.class, typeDocument, periode);
        long nouveau = dernier + 1;
        jdbc.update("""
                UPDATE compteur_numerotation SET dernier_numero = ?
                WHERE type_document = ? AND periode = ?
                """, nouveau, typeDocument, periode);
        String format = parametres.lire("FORMAT_NUMEROTATION", typeDocument)
                .orElse(typeDocument + "-AAAA-NNNNNN");
        return formater(format, periode, nouveau);
    }

    private String formater(String format, int periode, long numero) {
        String valeur = format.replace("AAAA", String.valueOf(periode));
        Matcher correspondance = CHIFFRES.matcher(valeur);
        StringBuffer resultat = new StringBuffer();
        while (correspondance.find()) {
            String motif = "%0" + correspondance.group().length() + "d";
            correspondance.appendReplacement(resultat,
                    Matcher.quoteReplacement(String.format(java.util.Locale.ROOT, motif, numero)));
        }
        correspondance.appendTail(resultat);
        return resultat.toString();
    }
}
