package scheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;
import java.util.stream.Collectors;

public class MoteurSimulation {

    // --- Classe interne représentant une photo complète du système à un instant T (pour Undo / Rejouer) ---
    public static class Snapshot {
        final int tick;
        final List<Processus> tousProcessus;
        final List<String> idsFilePrets;
        final String idProcessusActuel;
        final List<String> historiqueGantt;
        final int nbErreurs;

        Snapshot(int tick, List<Processus> processus, List<Processus> filePrets,
                 Processus actuel, List<String> gantt, int nbErreurs) {
            this.tick = tick;
            // Clonage profond de chaque processus
            this.tousProcessus = processus.stream().map(Processus::copier).collect(Collectors.toList());
            // On sauvegarde l'ordre exact des IDs dans la file des prêts
            this.idsFilePrets = filePrets.stream().map(Processus::getId).collect(Collectors.toList());
            this.idProcessusActuel = (actuel != null) ? actuel.getId() : null;
            this.historiqueGantt = new ArrayList<>(gantt);
            this.nbErreurs = nbErreurs;
        }
    }

    // --- Classe interne encapsulant le résultat de l'action du joueur à un tick ---
    public static class ResultatTour {
        public final boolean valide;
        public final String message;
        public final String idAttendu;

        public ResultatTour(boolean valide, String message, String idAttendu) {
            this.valide = valide;
            this.message = message;
            this.idAttendu = idAttendu;
        }
    }

    private final AlgorithmeOrdonnancement algorithme;
    private final boolean preemptif;

    private int tickCourant;
    private List<Processus> tousProcessus;
    private List<Processus> filePrets;
    private Processus processusActuel;
    private List<String> historiqueGantt;
    private int nbErreurs;

    // Pile d'historique contenant l'état prêt à être joué au début de chaque tick
    private final Stack<Snapshot> historiqueEtats;

    public MoteurSimulation(List<Processus> processusInitiaux, AlgorithmeOrdonnancement algorithme, boolean preemptif) {
        this.algorithme = algorithme;
        this.preemptif = preemptif;
        this.tickCourant = 0;
        this.tousProcessus = processusInitiaux.stream().map(Processus::copier).collect(Collectors.toList());
        this.filePrets = new ArrayList<>();
        this.processusActuel = null;
        this.historiqueGantt = new ArrayList<>();
        this.nbErreurs = 0;
        this.historiqueEtats = new Stack<>();

        // Prépare les arrivées à t = 0 et sauvegarde l'état initial
        preparerDebutTick();
        sauvegarderSnapshot();
    }

    /**
     * Étape préparatoire au début d'un tick :
     * 1. Décrémente les E/S en cours et remet les processus libérés dans la file des prêts.
     * 2. Fait entrer les nouveaux processus qui arrivent à tickCourant dans la file des prêts.
     */
    private void preparerDebutTick() {
        // 1. Gestion des E/S en cours (sauf à t = 0 où aucune E/S n'a encore démarré)
        if (tickCourant > 0) {
            for (Processus p : tousProcessus) {
                if (p.getEtat() == Processus.Etat.BLOQUE) {
                    p.decrementerTempsES();
                    if (p.getTempsESRestant() == 0) {
                        p.setEtat(Processus.Etat.PRET);
                        filePrets.add(p);
                    }
                }
            }
        }

        // 2. Arrivée des nouveaux processus à tickCourant
        for (Processus p : tousProcessus) {
            if (p.getEtat() == Processus.Etat.NOUVEAU && p.getDateArrivee() == tickCourant) {
                p.setEtat(Processus.Etat.PRET);
                filePrets.add(p);
            }
        }
    }

    private void sauvegarderSnapshot() {
        historiqueEtats.push(new Snapshot(tickCourant, tousProcessus, filePrets, processusActuel, historiqueGantt, nbErreurs));
    }

    /**
     * Permet de revenir en arrière d'un ou plusieurs ticks (ex: après une erreur ou pour rejouer un passage).
     */
    public boolean revenirEnArriere() {
        // On garde toujours au moins l'état initial (tick 0) dans la pile
        if (historiqueEtats.size() <= 1) {
            return false;
        }
        // On retire l'état actuel pour restaurer l'état précédent
        historiqueEtats.pop();
        restaurerSnapshot(historiqueEtats.peek());
        return true;
    }

    /**
     * Restaure complètement l'état de la simulation à partir d'un Snapshot.
     */
    private void restaurerSnapshot(Snapshot snap) {
        this.tickCourant = snap.tick;
        this.tousProcessus = snap.tousProcessus.stream().map(Processus::copier).collect(Collectors.toList());

        // Reconstitution exacte de filePrets dans le bon ordre
        this.filePrets = new ArrayList<>();
        for (String id : snap.idsFilePrets) {
            Processus p = trouverProcessusParId(id);
            if (p != null) {
                this.filePrets.add(p);
            }
        }

        this.processusActuel = (snap.idProcessusActuel != null) ? trouverProcessusParId(snap.idProcessusActuel) : null;
        this.historiqueGantt = new ArrayList<>(snap.historiqueGantt);
        this.nbErreurs = snap.nbErreurs;
    }

    private Processus trouverProcessusParId(String id) {
        if (id == null) return null;
        for (Processus p : tousProcessus) {
            if (p.getId().equalsIgnoreCase(id)) {
                return p;
            }
        }
        return null;
    }

    /**
     * Joue un tick selon le choix de l'utilisateur ("IDLE" ou ID d'un processus comme "P1").
     */
    public ResultatTour jouerTickJoueur(String choixUtilisateur) {
        // 1. Calcul du choix théorique attendu par l'algorithme
        Processus attendu = algorithme.choisirProchainProcessus(filePrets, processusActuel, preemptif);
        String idAttendu = (attendu != null) ? attendu.getId() : "IDLE";

        // Normalisation de la saisie utilisateur
        String choixNormalise = (choixUtilisateur == null || choixUtilisateur.trim().isEmpty())
                ? "IDLE" : choixUtilisateur.trim().toUpperCase();

        // 2. Vérification : le joueur a-t-il fait le bon choix ?
        if (!choixNormalise.equals(idAttendu.toUpperCase())) {
            nbErreurs++;
            String explication = genererExplicationErreur(attendu, choixNormalise);
            return new ResultatTour(false, explication, idAttendu);
        }

        // 3. Le choix est valide : on applique l'exécution du tick sur le CPU
        appliquerExecutionTick(attendu);
        return new ResultatTour(true, "Choix validé !", idAttendu);
    }

    /**
     * Applique concrètement l'exécution du processus élu sur le tick courant et fait avancer l'horloge.
     */
    private void appliquerExecutionTick(Processus elu) {
        // Gestion d'une éventuelle préemption (un autre processus était ELU et se fait éjecter)
        if (processusActuel != null && processusActuel != elu) {
            processusActuel.setEtat(Processus.Etat.PRET);
            processusActuel.resetQuantum();
            filePrets.add(processusActuel);
        }

        if (elu == null) {
            // CPU inactif (IDLE)
            processusActuel = null;
            historiqueGantt.add("IDLE");
        } else {
            // Si le processus venait de la file des prêts, on l'en retire
            filePrets.remove(elu);
            elu.setEtat(Processus.Etat.ELU);
            elu.setTickPremierPassageCpu(tickCourant);
            elu.incrementerTempsCpu();
            elu.incrementerQuantum();
            processusActuel = elu;
            historiqueGantt.add(elu.getId());
        }

        // Tous les processus restés dans la file des prêts ont attendu pendant ce tick
        for (Processus p : filePrets) {
            p.incrementerTempsAttente();
        }

        // Vérification de fin de tick pour le processus qui vient de s'exécuter
        if (processusActuel != null) {
            if (processusActuel.getTempsCpuRestant() == 0) {
                // Le processus a fini tout son travail CPU
                processusActuel.setEtat(Processus.Etat.TERMINE);
                processusActuel.setTickFin(tickCourant + 1);
                processusActuel = null;
            } else if (processusActuel.doitDemarrerES()) {
                // Le processus déclenche une opération d'Entrée/Sortie
                int dureeES = processusActuel.consommerDureeES();
                processusActuel.setEtat(Processus.Etat.BLOQUE);
                processusActuel.setTempsESRestant(dureeES);
                processusActuel.resetQuantum();
                processusActuel = null;
            } else if (algorithme instanceof AlgorithmeOrdonnancement.RoundRobin) {
                // En Round Robin, si le quantum est atteint, le processus libère le CPU et retourne en file des prêts
                int qMax = ((AlgorithmeOrdonnancement.RoundRobin) algorithme).getQuantum();
                if (processusActuel.getQuantumConsomme() >= qMax) {
                    processusActuel.setEtat(Processus.Etat.PRET);
                    processusActuel.resetQuantum();
                    filePrets.add(processusActuel);
                    processusActuel = null;
                }
            }
        }

        // Passage au tick suivant
        tickCourant++;
        if (!estTermine()) {
            preparerDebutTick();
            sauvegarderSnapshot();
        }
    }

    /**
     * Génère une simulation complète automatique (pour comparer en fin de partie avec l'algorithme de référence).
     */
    public static MoteurSimulation simulerReference(List<Processus> processusInitiaux,
                                                    AlgorithmeOrdonnancement algo, boolean preemptif) {
        MoteurSimulation ref = new MoteurSimulation(processusInitiaux, algo, preemptif);
        while (!ref.estTermine()) {
            Processus elu = algo.choisirProchainProcessus(ref.filePrets, ref.processusActuel, preemptif);
            ref.appliquerExecutionTick(elu);
        }
        return ref;
    }

    /**
     * Fournit un message pédagogique expliquant pourquoi le choix du joueur est incorrect.
     */
    private String genererExplicationErreur(Processus attendu, String choixJoueur) {
        if (attendu == null) {
            return "Aucun processus n'est prêt à s'exécuter : le CPU doit rester inactif (IDLE).";
        }
        if (!preemptif && processusActuel != null) {
            return String.format("Mode NON-PRÉEMPTIF : %s occupe déjà le CPU et n'a ni fini ni bloqué sur E/S. Il doit continuer !",
                    processusActuel.getId());
        }
        return String.format("Selon %s, le processus attendu était %s (Arrivée:%d, Restant:%d, Prio:%d) et non %s.",
                algorithme.getNom(preemptif), attendu.getId(), attendu.getDateArrivee(),
                attendu.getTempsCpuRestant(), attendu.getPriorite(), choixJoueur);
    }

    // --- Méthodes d'état et de calcul des indicateurs de performance ---

    public boolean estTermine() {
        for (Processus p : tousProcessus) {
            if (p.getEtat() != Processus.Etat.TERMINE) {
                return false;
            }
        }
        return true;
    }

    public double getTempsAttenteMoyen() {
        return tousProcessus.stream().mapToInt(Processus::getTempsAttente).average().orElse(0.0);
    }

    public double getTempsRotationMoyen() {
        return tousProcessus.stream().mapToInt(Processus::getTempsRotation).average().orElse(0.0);
    }

    public double getTempsReponseMoyen() {
        return tousProcessus.stream().mapToInt(Processus::getTempsReponse).average().orElse(0.0);
    }

    public double getTauxUtilisationCpu() {
        if (historiqueGantt.isEmpty()) return 0.0;
        long ticksActifs = historiqueGantt.stream().filter(id -> !id.equals("IDLE")).count();
        return (ticksActifs * 100.0) / historiqueGantt.size();
    }

    // --- Getters pour l'affichage dans Main ---
    public int getTickCourant() { return tickCourant; }
    public List<Processus> getTousProcessus() { return tousProcessus; }
    public List<Processus> getFilePrets() { return filePrets; }
    public Processus getProcessusActuel() { return processusActuel; }
    public List<String> getHistoriqueGantt() { return historiqueGantt; }
    public int getNbErreurs() { return nbErreurs; }
    public AlgorithmeOrdonnancement getAlgorithme() { return algorithme; }
    public boolean isPreemptif() { return preemptif; }
}