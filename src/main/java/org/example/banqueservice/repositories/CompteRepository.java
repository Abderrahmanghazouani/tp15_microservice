package org.example.banqueservice.repositories;

import org.example.banqueservice.entities.Compte;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompteRepository extends JpaRepository<Compte, Long> {
    // coalesce : renvoie 0 au lieu de null quand il n'y a aucun compte (sinon NullPointerException)
    @Query("select coalesce(sum(c.solde), 0) from Compte c")
    double sumSoldes();
}
