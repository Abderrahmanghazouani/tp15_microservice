package org.example.banqueservice.dto;


import lombok.*;
import org.example.banqueservice.entities.TypeTransaction;

@Data @NoArgsConstructor @AllArgsConstructor
public class TransactionRequest {
    private Long compteId;
    private double montant;
    private TypeTransaction type;
}
