package scheduler;

import java.util.Comparator;
import java.util.List;

/**
 * Interface représentant une politique d'ordonnancement (Patron Stratégie).
 */
public interface AlgorithmeOrdonnancement {

    String getNom(boolean preemptif);

    /**
     * Détermine quel processus doit occuper le CPU pour le tick courant.
     *
     * @param filePrets       Liste ordonnée (FIFO) des processus actuellement à l'état PRET.
     * @param processusActuel Le processus qui était ELU au tick précédent (null si CPU libre ou si le processus vient de finir/bloquer).
     * @param preemptif       True si la préemption est activée, False sinon.
     * @return Le processus élu pour ce tick, ou null si aucun processus n'est prêt (CPU Idle).
     */
    Processus choisirProchainProcessus(List<Processus> filePrets, Processus processusActuel, boolean preemptif);

    // =========================================================================
    // 1. ALGORITHME FIFO / FCFS (First Come, First Served)
    // =========================================================================
    class FIFO implements AlgorithmeOrdonnancement {
        @Override
        public String getNom(boolean preemptif) {
            return "FIFO (First-In, First-Out)";
        }

        @Override
        public Processus choisirProchainProcessus(List<Processus> filePrets, Processus processusActuel, boolean preemptif) {
            // Si un processus tourne déjà, il garde toujours la main (même si préemptif, car c'est le plus ancien)
            if (processusActuel != null) {
                return processusActuel;
            }
            // Sinon, on prend le premier arrivé dans la file des prêts (index 0)
            return filePrets.isEmpty() ? null : filePrets.get(0);
        }
    }

    // =========================================================================
    // 2. ALGORITHME SJF (Non-préemptif) / SRTF (Préemptif)
    // =========================================================================
    class SJF implements AlgorithmeOrdonnancement {
        @Override
        public String getNom(boolean preemptif) {
            return preemptif ? "SRTF (Shortest Remaining Time First - Préemptif)" : "SJF (Shortest Job First - Non-préemptif)";
        }

        @Override
        public Processus choisirProchainProcessus(List<Processus> filePrets, Processus processusActuel, boolean preemptif) {
            // Mode non-préemptif : si un processus occupe déjà le CPU, on ne l'interrompt pas
            if (!preemptif && processusActuel != null) {
                return processusActuel;
            }

            // On cherche le processus avec le plus petit temps CPU restant dans la file des prêts
            // En cas d'égalité, min() conserve le premier trouvé (ordre d'arrivée dans la file)
            Processus meilleurCandidat = filePrets.stream()
                    .min(Comparator.comparingInt(Processus::getTempsCpuRestant))
                    .orElse(null);

            // Si aucun processus n'occupe le CPU, on prend le meilleur candidat
            if (processusActuel == null) {
                return meilleurCandidat;
            }

            // En mode préemptif : le candidat n'éjecte le processus actuel que s'il est STRICTEMENT plus court
            // (en cas d'égalité, on garde processusActuel pour éviter un changement de contexte inutile)
            if (meilleurCandidat != null && meilleurCandidat.getTempsCpuRestant() < processusActuel.getTempsCpuRestant()) {
                return meilleurCandidat;
            }

            return processusActuel;
        }
    }

    // =========================================================================
    // 3. ALGORITHME À PRIORITÉ STATIQUE (Préemptif ou Non-préemptif)
    // =========================================================================
    class Priorite implements AlgorithmeOrdonnancement {
        @Override
        public String getNom(boolean preemptif) {
            return "Priorité Statique (" + (preemptif ? "Préemptif" : "Non-préemptif") + ")";
        }

        @Override
        public Processus choisirProchainProcessus(List<Processus> filePrets, Processus processusActuel, boolean preemptif) {
            // Mode non-préemptif : le processus en cours garde la main jusqu'à sa fin ou son blocage E/S
            if (!preemptif && processusActuel != null) {
                return processusActuel;
            }

            // Convention : plus le chiffre de priorité est PETIT, plus le processus est prioritaire (ex: 1 > 5)
            Processus meilleurCandidat = filePrets.stream()
                    .min(Comparator.comparingInt(Processus::getPriorite))
                    .orElse(null);

            if (processusActuel == null) {
                return meilleurCandidat;
            }

            // En mode préemptif : éjection uniquement si priorité STRICTEMENT supérieure (chiffre plus petit)
            if (meilleurCandidat != null && meilleurCandidat.getPriorite() < processusActuel.getPriorite()) {
                return meilleurCandidat;
            }

            return processusActuel;
        }
    }

    // =========================================================================
    // 4. ALGORITHME ROUND ROBIN (Tourniquet avec Quantum)
    // =========================================================================
    class RoundRobin implements AlgorithmeOrdonnancement {
        private final int quantum;

        public RoundRobin(int quantum) {
            if (quantum <= 0) {
                throw new IllegalArgumentException("Le quantum doit être strictement supérieur à 0.");
            }
            this.quantum = quantum;
        }

        public int getQuantum() {
            return quantum;
        }

        @Override
        public String getNom(boolean preemptif) {
            return "Round Robin (Quantum = " + quantum + ")";
        }

        @Override
        public Processus choisirProchainProcessus(List<Processus> filePrets, Processus processusActuel, boolean preemptif) {
            // Si un processus est en cours et n'a pas encore épuisé son quantum, il continue
            if (processusActuel != null && processusActuel.getQuantumConsomme() < quantum) {
                return processusActuel;
            }

            // Sinon (soit CPU libre, soit quantum expiré) :
            // Le moteur de simulation aura replacé l'ancien processus à la fin de filePrets si son quantum était expiré.
            // On prend donc simplement la tête de file (index 0).
            if (!filePrets.isEmpty()) {
                return filePrets.get(0);
            }

            // Cas particulier : le quantum a expiré mais personne d'autre n'est prêt -> le processus actuel garde la main
            return processusActuel;
        }
    }
}