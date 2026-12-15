package scheduler;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Scanner;
import java.util.stream.Collectors;

public class Main {

    private static final Scanner scanner = new Scanner(System.in);

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println("              JEU DE L'ORDONNANCEUR (CPU SCHEDULER)              ");
        System.out.println("=================================================================");

        boolean continuer = true;
        while (continuer) {
            try {
                // 1. Chargement ou génération des processus
                List<Processus> processus = menuSelectionProcessus();
                afficherTableauProcessusInitiaux(processus);

                // 2. Choix de l'algorithme et de la préemption
                AlgorithmeOrdonnancement algo = menuSelectionAlgorithme();
                boolean preemptif = menuSelectionPreemption(algo);

                // 3. Initialisation du moteur de jeu et calcul de la référence
                MoteurSimulation moteurJoueur = new MoteurSimulation(processus, algo, preemptif);
                MoteurSimulation moteurRef = MoteurSimulation.simulerReference(processus, algo, preemptif);

                // 4. Lancement de la partie interactive (s'arrête en cas d'erreur)
                jouerPartie(moteurJoueur);

                // 5. Affichage du diagramme de Gantt (Joueur vs Référence) et des indicateurs
                afficherBilanFinal(moteurJoueur, moteurRef);

            } catch (Exception e) {
                System.out.println("\n[ERREUR] " + e.getMessage());
            }

            System.out.print("\nVoulez-vous rejouer une nouvelle partie ? (O/N) : ");
            String rep = scanner.nextLine().trim().toUpperCase();
            continuer = rep.equals("O") || rep.equals("OUI");
        }

        System.out.println("Fin du programme. À bientôt !");
    }

    // =========================================================================
    // MENUS DE CONFIGURATION
    // =========================================================================

    private static List<Processus> menuSelectionProcessus() throws IOException {
        System.out.println("\n--- 1. SOURCE DES PROCESSUS ---");
        System.out.println("1. Générer une partie aléatoire");
        System.out.println("2. Charger depuis un fichier CSV");
        System.out.println("3. Générer un fichier d'exemple (scenario_exemple.csv) et le charger");
        System.out.print("Votre choix [1-3] : ");

        String choix = scanner.nextLine().trim();
        switch (choix) {
            case "2":
                System.out.print("Chemin du fichier CSV (ex: scenario_exemple.csv) : ");
                String chemin = scanner.nextLine().trim();
                return ChargeurProcessus.chargerDepuisFichier(chemin);

            case "3":
                String fichierExemple = "scenario_exemple.csv";
                ChargeurProcessus.creerFichierExemple(fichierExemple);
                System.out.println("-> Fichier '" + new File(fichierExemple).getAbsolutePath() + "' créé avec succès.");
                return ChargeurProcessus.chargerDepuisFichier(fichierExemple);

            case "1":
            default:
                System.out.print("Nombre de processus à générer (défaut 4) : ");
                String nbStr = scanner.nextLine().trim();
                int nb = nbStr.isEmpty() ? 4 : Integer.parseInt(nbStr);

                System.out.print("Inclure des phases d'Entrées/Sorties (E/S) ? (O/N, défaut O) : ");
                String esStr = scanner.nextLine().trim().toUpperCase();
                boolean avecES = !esStr.equals("N");

                return ChargeurProcessus.genererAleatoirement(nb, avecES);
        }
    }

    private static AlgorithmeOrdonnancement menuSelectionAlgorithme() {
        System.out.println("\n--- 2. ALGORITHME D'ORDONNANCEMENT ---");
        System.out.println("1. FIFO / FCFS (Premier arrivé, premier servi)");
        System.out.println("2. SJF / SRTF (Plus court temps restant d'abord)");
        System.out.println("3. Priorité Statique (1 = plus haute priorité)");
        System.out.println("4. Round Robin (Tourniquet avec Quantum)");
        System.out.print("Votre choix [1-4] : ");

        String choix = scanner.nextLine().trim();
        switch (choix) {
            case "2":
                return new AlgorithmeOrdonnancement.SJF();
            case "3":
                return new AlgorithmeOrdonnancement.Priorite();
            case "4":
                System.out.print("Taille du quantum (défaut 2) : ");
                String qStr = scanner.nextLine().trim();
                int q = qStr.isEmpty() ? 2 : Integer.parseInt(qStr);
                return new AlgorithmeOrdonnancement.RoundRobin(q);
            case "1":
            default:
                return new AlgorithmeOrdonnancement.FIFO();
        }
    }

    private static boolean menuSelectionPreemption(AlgorithmeOrdonnancement algo) {
        if (algo instanceof AlgorithmeOrdonnancement.RoundRobin) {
            System.out.println("-> Round Robin est intrinsèquement préemptif (par quantum).");
            return true;
        }
        if (algo instanceof AlgorithmeOrdonnancement.FIFO) {
            System.out.println("-> FIFO est intrinsèquement non-préemptif.");
            return false;
        }
        System.out.print("Activer la préemption ? (O/N, défaut O) : ");
        String rep = scanner.nextLine().trim().toUpperCase();
        return !rep.equals("N");
    }

    // =========================================================================
    // BOUCLE DE JEU INTERACTIVE
    // =========================================================================

    private static boolean jouerPartie(MoteurSimulation moteur) {
        System.out.println("\n=================================================================");
        System.out.println("DÉBUT DE LA SIMULATION : " + moteur.getAlgorithme().getNom(moteur.isPreemptif()));
        System.out.println("Commandes : tapez l'ID du processus (ex: P1), IDLE, ou UNDO pour annuler.");
        System.out.println("=================================================================");

        while (!moteur.estTermine()) {
            afficherEtatTick(moteur);

            System.out.print("\n[Tick " + moteur.getTickCourant() + "] Quel processus élire sur le CPU ? : ");
            String saisie = scanner.nextLine().trim().toUpperCase();

            // Commande de retour en arrière manuel
            if (saisie.equals("UNDO") || saisie.equals("Z")) {
                if (moteur.revenirEnArriere()) {
                    System.out.println("<< Retour au tick " + moteur.getTickCourant() + " effectué.");
                } else {
                    System.out.println("<< Impossible : vous êtes déjà au tout début (Tick 0).");
                }
                continue;
            }

            // Validation du coup par le moteur
            MoteurSimulation.ResultatTour res = moteur.jouerTickJoueur(saisie);

            if (res.valide) {
                System.out.println("✔ " + res.message);
            } else {
                System.out.println("\n✘ GAME OVER — ERREUR D'ORDONNANCEMENT au Tick " + moteur.getTickCourant() + " !");
                System.out.println("  Raison : " + res.message);
                System.out.println("  -> La partie s'arrête ici.");
                return false; // Sort immédiatement de la partie
            }
        }
        return true; // Partie terminée sans erreur
    }

    private static void afficherEtatTick(MoteurSimulation moteur) {
        System.out.println("\n-----------------------------------------------------------------");
        System.out.println("HORLOGE SYSTÈME : TICK " + moteur.getTickCourant()
                + " | Gantt actuel : " + String.join(" -> ", moteur.getHistoriqueGantt()));
        System.out.println("-----------------------------------------------------------------");

        // Processus actuellement sur le CPU (avant décision de ce tick)
        Processus actuel = moteur.getProcessusActuel();
        if (actuel != null) {
            String infoQuantum = "";
            if (moteur.getAlgorithme() instanceof AlgorithmeOrdonnancement.RoundRobin) {
                int qMax = ((AlgorithmeOrdonnancement.RoundRobin) moteur.getAlgorithme()).getQuantum();
                infoQuantum = " | Quantum : " + actuel.getQuantumConsomme() + "/" + qMax;
            }
            System.out.printf("CPU EN COURS : %s (Restant: %d/%d | Prio: %d%s)%n",
                    actuel.getId(), actuel.getTempsCpuRestant(), actuel.getDureeTotaleCpu(),
                    actuel.getPriorite(), infoQuantum);
        } else {
            System.out.println("CPU EN COURS : [LIBRE]");
        }

        // File des processus PRETS
        List<Processus> prets = moteur.getFilePrets();
        if (prets.isEmpty()) {
            System.out.println("FILE PRÊTS   : (Vide)");
        } else {
            System.out.println("FILE PRÊTS (ordre FIFO) :");
            for (Processus p : prets) {
                System.out.printf("  - %-4s | Arrivée: %-2d | Restant: %d/%d | Priorité: %d | Prochaines E/S: %s%n",
                        p.getId(), p.getDateArrivee(), p.getTempsCpuRestant(), p.getDureeTotaleCpu(),
                        p.getPriorite(), p.getPhasesES().isEmpty() ? "Aucune" : p.getPhasesES().entrySet().stream().map(e -> "après " + e.getKey() + " CPU -> pause " + e.getValue() + "t").collect(Collectors.joining(", ")));
            }
        }

        // Processus BLOQUES en E/S
        List<Processus> bloques = moteur.getTousProcessus().stream()
                .filter(p -> p.getEtat() == Processus.Etat.BLOQUE)
                .collect(Collectors.toList());
        if (!bloques.isEmpty()) {
            System.out.print("EN E/S (BLOQUÉS) : ");
            for (Processus p : bloques) {
                System.out.printf("%s (fin E/S dans %d tick(s))  ", p.getId(), p.getTempsESRestant());
            }
            System.out.println();
        }

        // Processus pas encore arrivés (NOUVEAU)
        List<Processus> futurs = moteur.getTousProcessus().stream()
                .filter(p -> p.getEtat() == Processus.Etat.NOUVEAU)
                .collect(Collectors.toList());
        if (!futurs.isEmpty()) {
            System.out.print("À VENIR          : ");
            for (Processus p : futurs) {
                System.out.printf("%s (arrive à t=%d)  ", p.getId(), p.getDateArrivee());
            }
            System.out.println();
        }
    }

    // =========================================================================
    // AFFICHAGE INITIAL ET BILAN FINAL (GANTT + KPI)
    // =========================================================================

    private static void afficherTableauProcessusInitiaux(List<Processus> processus) {
        System.out.println("\nJeu de processus chargé :");
        System.out.println("+------+---------+-----------+----------+----------------------+");
        System.out.println("| ID   | Arrivée | Durée CPU | Priorité | Phases E/S (cpu:dur) |");
        System.out.println("+------+---------+-----------+----------+----------------------+");
        for (Processus p : processus) {
            String es = p.getPhasesES().isEmpty() ? "Aucune" : p.getPhasesES().toString();
            System.out.printf("| %-4s | %-7d | %-9d | %-8d | %-20s |%n",
                    p.getId(), p.getDateArrivee(), p.getDureeTotaleCpu(), p.getPriorite(), es);
        }
        System.out.println("+------+---------+-----------+----------+----------------------+");
    }

    private static void afficherBilanFinal(MoteurSimulation joueur, MoteurSimulation ref) {
        System.out.println("\n=================================================================");
        System.out.println("                    BILAN DE FIN DE PARTIE                       ");
        System.out.println("=================================================================");
        System.out.println("Algorithme : " + joueur.getAlgorithme().getNom(joueur.isPreemptif()));
        System.out.println("Statut     : " + (joueur.estTermine() ? "VICTOIRE (Partie complétée)" : "DÉFAITE (Arrêt sur erreur au tick " + joueur.getTickCourant() + ")"));

        // 1. Diagrammes de Gantt ASCII comparatifs
        System.out.println("\n--- DIAGRAMME DE GANTT (VOTRE PARTIE) ---");
        afficherGanttAscii(joueur.getHistoriqueGantt());

        System.out.println("\n--- DIAGRAMME DE GANTT (ALGORITHME DE RÉFÉRENCE) ---");
        afficherGanttAscii(ref.getHistoriqueGantt());

        // 2. Détail des métriques par processus (Partie du joueur)
        System.out.println("\n--- INDICATEURS PAR PROCESSUS (VOTRE PARTIE) ---");
        System.out.println("+------+---------+-------+-----+---------+---------+----------+");
        System.out.println("| ID   | Arrivée | Burst | Fin | Réponse | Attente | Rotation |");
        System.out.println("+------+---------+-------+-----+---------+---------+----------+");
        for (Processus p : joueur.getTousProcessus()) {
            String finStr = (p.getTickFin() >= 0) ? String.valueOf(p.getTickFin()) : "-";
            System.out.printf("| %-4s | %-7d | %-5d | %-3s | %-7d | %-7d | %-8d |%n",
                    p.getId(), p.getDateArrivee(), p.getDureeTotaleCpu(), finStr,
                    p.getTempsReponse(), p.getTempsAttente(), p.getTempsRotation());
        }
        System.out.println("+------+---------+-------+-----+---------+---------+----------+");

        // 3. Comparatif global Joueur vs Référence
        System.out.println("\n--- COMPARATIF GLOBAL DES PERFORMANCES ---");
        System.out.printf("%-32s | %-12s | %-12s%n", "Indicateur", "Joueur", "Référence");
        System.out.println("---------------------------------+--------------+-------------");
        System.out.printf("%-32s | %-12.2f | %-12.2f%n", "Temps d'attente moyen (ticks)",
                joueur.getTempsAttenteMoyen(), ref.getTempsAttenteMoyen());
        System.out.printf("%-32s | %-12.2f | %-12.2f%n", "Temps de rotation moyen (ticks)",
                joueur.getTempsRotationMoyen(), ref.getTempsRotationMoyen());
        System.out.printf("%-32s | %-12.2f | %-12.2f%n", "Temps de réponse moyen (ticks)",
                joueur.getTempsReponseMoyen(), ref.getTempsReponseMoyen());
        System.out.printf("%-32s | %-11.1f%% | %-11.1f%%%n", "Taux d'utilisation CPU",
                joueur.getTauxUtilisationCpu(), ref.getTauxUtilisationCpu());
    }

    /**
     * Dessine un diagramme de Gantt lisible en ASCII avec l'échelle des ticks en dessous.
     */
    private static void afficherGanttAscii(List<String> gantt) {
        StringBuilder ligneHaut = new StringBuilder("+");
        StringBuilder ligneMilieu = new StringBuilder("|");
        StringBuilder ligneTicks = new StringBuilder("0");

        for (int t = 0; t < gantt.size(); t++) {
            String cell = String.format(" %-4s ", gantt.get(t));
            ligneHaut.append("------+");
            ligneMilieu.append(cell).append("|");
            ligneTicks.append(String.format("%7d", t + 1));
        }

        System.out.println(ligneHaut);
        System.out.println(ligneMilieu);
        System.out.println(ligneHaut);
        System.out.println(ligneTicks);
    }
}