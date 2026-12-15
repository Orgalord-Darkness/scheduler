package scheduler;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class ChargeurProcessus {

    /**
     * Charge une liste de processus depuis un fichier CSV.
     * Format attendu par ligne : ID;DateArrivee;DureeCPU;Priorite;PhasesES
     * Exemple : P1;0;6;2;2:3,4:1
     */
    public static List<Processus> chargerDepuisFichier(String cheminFichier) throws IOException {
        List<Processus> liste = new ArrayList<>();

        try (BufferedReader br = new BufferedReader(new FileReader(cheminFichier))) {
            String ligne;
            int numeroLigne = 0;

            while ((ligne = br.readLine()) != null) {
                numeroLigne++;
                ligne = ligne.trim();

                // Ignorer les lignes vides et les commentaires commençant par '#'
                if (ligne.isEmpty() || ligne.startsWith("#")) {
                    continue;
                }

                // Le paramètre -1 dans split() permet de conserver une dernière colonne vide (si aucune E/S)
                String[] colonnes = ligne.split(";", -1);
                if (colonnes.length < 4) {
                    throw new IllegalArgumentException("Erreur ligne " + numeroLigne + " : format invalide (attendu : ID;Arrivee;Duree;Priorite;[ES])");
                }

                try {
                    String id = colonnes[0].trim();
                    int dateArrivee = Integer.parseInt(colonnes[1].trim());
                    int dureeCpu = Integer.parseInt(colonnes[2].trim());
                    int priorite = Integer.parseInt(colonnes[3].trim());

                    if (dateArrivee < 0 || dureeCpu <= 0) {
                        throw new IllegalArgumentException("Ligne " + numeroLigne + " : dateArrivee >= 0 et dureeCpu > 0 requis.");
                    }

                    // Parsing de la 5ème colonne optionnelle : les phases d'E/S
                    Map<Integer, Integer> phasesES = new HashMap<>();
                    if (colonnes.length >= 5 && !colonnes[4].trim().isEmpty()) {
                        String[] pairesES = colonnes[4].trim().split(",");
                        for (String paire : pairesES) {
                            String[] kv = paire.trim().split(":");
                            if (kv.length != 2) {
                                throw new IllegalArgumentException("Ligne " + numeroLigne + " : format E/S invalide ('" + paire + "'), attendu 'tickCpu:dureeES'");
                            }
                            int tickDeclenchement = Integer.parseInt(kv[0].trim());
                            int dureeES = Integer.parseInt(kv[1].trim());

                            // Une E/S ne peut se déclencher qu'entre 1 et dureeCpu - 1
                            if (tickDeclenchement <= 0 || tickDeclenchement >= dureeCpu || dureeES <= 0) {
                                throw new IllegalArgumentException("Ligne " + numeroLigne + " : E/S incohérente (" + paire + ") pour une durée CPU de " + dureeCpu);
                            }
                            phasesES.put(tickDeclenchement, dureeES);
                        }
                    }

                    liste.add(new Processus(id, dateArrivee, dureeCpu, priorite, phasesES));

                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Erreur de nombre à la ligne " + numeroLigne + " : " + e.getMessage());
                }
            }
        }

        if (liste.isEmpty()) {
            throw new IllegalArgumentException("Le fichier ne contient aucun processus valide.");
        }

        return liste;
    }

    /**
     * Génère aléatoirement un ensemble équilibré de processus pour lancer une partie rapide.
     *
     * @param nbProcessus Nombre de processus à créer (ex: 4 à 6)
     * @param avecES      True pour inclure des phases d'Entrées/Sorties aléatoires
     */
    public static List<Processus> genererAleatoirement(int nbProcessus, boolean avecES) {
        List<Processus> liste = new ArrayList<>();
        Random rand = new Random();
        int arriveeCourante = 0;

        for (int i = 1; i <= nbProcessus; i++) {
            String id = "P" + i;

            // Le premier processus arrive toujours à t=0 pour éviter un démarrage à vide
            if (i == 1) {
                arriveeCourante = 0;
            } else {
                // Les suivants arrivent 0 à 3 ticks après le précédent (créant de la concurrence)
                arriveeCourante += rand.nextInt(4);
            }

            // Durée CPU entre 2 et 7 ticks (assez court pour jouer une partie fluide en console)
            int dureeCpu = 2 + rand.nextInt(6);

            // Priorité entre 1 (haute) et 5 (basse)
            int priorite = 1 + rand.nextInt(5);

            // Génération éventuelle d'une phase d'E/S (environ 50 % de chance si dureeCpu >= 3)
            Map<Integer, Integer> phasesES = new HashMap<>();
            if (avecES && dureeCpu >= 3 && rand.nextBoolean()) {
                // Déclenchement strictement entre 1 et dureeCpu - 1
                int tickDeclenchement = 1 + rand.nextInt(dureeCpu - 1);
                int dureeES = 2 + rand.nextInt(3); // Durée E/S entre 2 et 4 ticks
                phasesES.put(tickDeclenchement, dureeES);
            }

            liste.add(new Processus(id, arriveeCourante, dureeCpu, priorite, phasesES));
        }

        return liste;
    }

    /**
     * Crée un fichier CSV d'exemple sur le disque pour faciliter les tests et la démonstration.
     */
    public static void creerFichierExemple(String cheminFichier) throws IOException {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(cheminFichier))) {
            bw.write("# Fichier de scenario pour le Jeu de l'Ordonnanceur\n");
            bw.write("# Format : ID;DateArrivee;DureeCPU;Priorite;PhasesES (tickCpu:dureeES)\n");
            bw.write("P1;0;5;2;2:3\n");
            bw.write("P2;1;3;1;\n");
            bw.write("P3;2;6;3;1:2,4:2\n");
            bw.write("P4;4;4;2;\n");
        }
    }
}