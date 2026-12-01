package org.example.banqueservice.repositories;



import org.example.banqueservice.entities.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    List<Transaction> findByCompte(Compte compte);

    @Query("select coalesce(sum(t.montant), 0) from Transaction t where t.type = :type")
    double sumByType(@Param("type") TypeTransaction type);
}