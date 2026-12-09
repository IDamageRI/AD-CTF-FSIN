package com.harborflow.documents.repository;

import com.harborflow.documents.entity.DocumentShareEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DocumentShareEventRepository extends JpaRepository<DocumentShareEvent, UUID> {
}
