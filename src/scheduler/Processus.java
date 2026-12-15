package scheduler;

import java.util.HashMap;
import java.util.Map;

public class Processus {

    // Les 5 états possibles d'un processus dans le cycle de vie classique
    public enum Etat {
        NOUVEAU,    // Pas encore arrivé dans le système (t < dateArrivee)
        PRET,       // Arrivé et en attente du processeur
        ELU,        // En cours d'exécution sur le processeur
        BLOQUE,     // En attente de fin d'une opération d'Entrée/Sortie (E/S)
        TERMINE     // Exécution complètement achevée
    }

    // --- Caractéristiques fixes (définies au départ) ---
    private final String id;                // Nom du processus (ex: "P1")
    private final int dateArrivee;          // Tick d'arrivée dans la file des prêts
    private final int dureeTotaleCpu;       // Temps CPU total nécessaire (Burst time)
    private final int priorite;             // Priorité (convention : plus le chiffre est PETIT, plus il est prioritaire)
    // Clé = nombre de ticks CPU exécutés déclenchant l'E/S | Valeur = durée de cette E/S
    private final Map<Integer, Integer> phasesES;

    // --- Variables dynamiques (évoluent à chaque tick) ---
    private Etat etat;
    private int tempsCpuEffectue;           // Nombre de ticks déjà passés sur le CPU
    private int tempsESRestant;             // Si BLOQUE, nombre de ticks restants avant retour à PRET
    private int quantumConsomme;            // Pour Round Robin : ticks consommés dans le quantum actuel

    // --- Variables pour les indicateurs de performance (KPI) ---
    private int tickPremierPassageCpu;      // Pour calculer le temps de réponse (-1 tant que jamais élu)
    private int tickFin;                    // Tick exact où le processus passe à TERMINE
    private int tempsAttente;               // Nombre de ticks passés à l'état PRET (à attendre le CPU)

    // Constructeur principal
    public Processus(String id, int dateArrivee, int dureeTotaleCpu, int priorite, Map<Integer, Integer> phasesES) {
        this.id = id;
        this.dateArrivee = dateArrivee;
        this.dureeTotaleCpu = dureeTotaleCpu;
        this.priorite = priorite;
        // On copie la map pour éviter toute modification externe accidentelle
        this.phasesES = (phasesES != null) ? new HashMap<>(phasesES) : new HashMap<>();

        // Initialisation de l'état au démarrage de la simulation
        this.etat = Etat.NOUVEAU;
        this.tempsCpuEffectue = 0;
        this.tempsESRestant = 0;
        this.quantumConsomme = 0;
        this.tickPremierPassageCpu = -1;
        this.tickFin = -1;
        this.tempsAttente = 0;
    }

    // Constructeur privé utilisé uniquement par la méthode copier() pour dupliquer l'état exact
    private Processus(Processus source) {
        this.id = source.id;
        this.dateArrivee = source.dateArrivee;
        this.dureeTotaleCpu = source.dureeTotaleCpu;
        this.priorite = source.priorite;
        this.phasesES = new HashMap<>(source.phasesES);

        this.etat = source.etat;
        this.tempsCpuEffectue = source.tempsCpuEffectue;
        this.tempsESRestant = source.tempsESRestant;
        this.quantumConsomme = source.quantumConsomme;
        this.tickPremierPassageCpu = source.tickPremierPassageCpu;
        this.tickFin = source.tickFin;
        this.tempsAttente = source.tempsAttente;
    }

    // Crée un clone indépendant du processus à l'instant T (indispensable pour le retour en arrière)
    public Processus copier() {
        return new Processus(this);
    }

    // Calcule le temps CPU qu'il reste à exécuter (utile pour SRTF / SJF)
    public int getTempsCpuRestant() {
        return dureeTotaleCpu - tempsCpuEffectue;
    }

    // Vérifie si le processus doit déclencher une E/S maintenant
    public boolean doitDemarrerES() {
        return phasesES.containsKey(tempsCpuEffectue) && getTempsCpuRestant() > 0;
    }

    // Récupère la durée de l'E/S prévue à cet instant et la retire pour ne pas la rejouer en boucle
    public int consommerDureeES() {
        Integer duree = phasesES.remove(tempsCpuEffectue);
        return (duree != null) ? duree : 0;
    }

    // --- Indicateurs de performance finaux ---

    // Temps de rotation (Turnaround Time) = Date de fin - Date d'arrivée
    public int getTempsRotation() {
        return (tickFin >= 0) ? (tickFin - dateArrivee) : 0;
    }

    // Temps de réponse (Response Time) = Premier passage CPU - Date d'arrivée
    public int getTempsReponse() {
        return (tickPremierPassageCpu >= 0) ? (tickPremierPassageCpu - dateArrivee) : 0;
    }

    // --- Getters et Setters ---
    public String getId() { return id; }
    public int getDateArrivee() { return dateArrivee; }
    public int getDureeTotaleCpu() { return dureeTotaleCpu; }
    public int getPriorite() { return priorite; }
    public Map<Integer, Integer> getPhasesES() { return phasesES; }

    public Etat getEtat() { return etat; }
    public void setEtat(Etat etat) { this.etat = etat; }

    public int getTempsCpuEffectue() { return tempsCpuEffectue; }
    public void incrementerTempsCpu() { this.tempsCpuEffectue++; }

    public int getTempsESRestant() { return tempsESRestant; }
    public void setTempsESRestant(int tempsESRestant) { this.tempsESRestant = tempsESRestant; }
    public void decrementerTempsES() { if (this.tempsESRestant > 0) this.tempsESRestant--; }

    public int getQuantumConsomme() { return quantumConsomme; }
    public void incrementerQuantum() { this.quantumConsomme++; }
    public void resetQuantum() { this.quantumConsomme = 0; }

    public int getTickPremierPassageCpu() { return tickPremierPassageCpu; }
    public void setTickPremierPassageCpu(int tick) {
        if (this.tickPremierPassageCpu == -1) { // On ne l'enregistre que la toute première fois
            this.tickPremierPassageCpu = tick;
        }
    }

    public int getTickFin() { return tickFin; }
    public void setTickFin(int tickFin) { this.tickFin = tickFin; }

    public int getTempsAttente() { return tempsAttente; }
    public void incrementerTempsAttente() { this.tempsAttente++; }

    @Override
    public String toString() {
        String infoES = phasesES.isEmpty() ? "Aucune" : phasesES.toString();
        return String.format("%s [Arrivée:%d | Restant:%d/%d | Prio:%d | E/S:%s | État:%s]",
                id, dateArrivee, getTempsCpuRestant(), dureeTotaleCpu, priorite, infoES, etat);
    }
}