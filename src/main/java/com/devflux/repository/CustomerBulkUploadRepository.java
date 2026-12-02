package com.devflux.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devflux.entity.CustomerBulkUploadEntity;

public interface CustomerBulkUploadRepository extends JpaRepository<com.devflux.entity.CustomerBulkUploadEntity, Long>
{
	Optional<CustomerBulkUploadEntity> findFirstByStatusOrderByIdAsc(String status);

    List<CustomerBulkUploadEntity> findByStatus(String status);

    List<CustomerBulkUploadEntity> findByStatusOrderByIdAsc(CustomerBulkUploadEntity.Status status);

    List<CustomerBulkUploadEntity> findByCreatedByOrderByIdDesc(String createdBy);
}
