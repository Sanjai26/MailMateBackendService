package com.devflux.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.devflux.entity.CustomerBulkUploadEntity;
import com.devflux.entity.CustomerBulkUploadEntity.Status;
import com.devflux.repository.CustomerBulkUploadRepository;

import jakarta.annotation.PostConstruct;

@Service
public class CustomerBulkUploadStorageService
{
    @Value("${app.bulk-upload.dir}")
    private String baseDir;

    private final CustomerBulkUploadRepository repo;

    private Path inputDir;
    private Path resultDir;

    CustomerBulkUploadStorageService(CustomerBulkUploadRepository repo) {
        this.repo = repo;
    }

    @PostConstruct
    void init() throws IOException
    {
        inputDir = Paths.get(baseDir, "input").toAbsolutePath();
        resultDir = Paths.get(baseDir, "result").toAbsolutePath();
        Files.createDirectories(inputDir);
        Files.createDirectories(resultDir);
    }

    public CustomerBulkUploadEntity save(MultipartFile file, String user) throws IOException
    {
        String stored = UUID.randomUUID() + ".xlsx";   // generated name, so no path traversal
        file.transferTo(inputDir.resolve(stored));

        CustomerBulkUploadEntity e = new CustomerBulkUploadEntity();
        e.setOriginalName(file.getOriginalFilename());
        e.setInputFileName(stored);
        e.setStatus(Status.PENDING);
        e.setCreatedBy(user);
        e.setCreatedAt(LocalDateTime.now());
        return repo.save(e);
    }

    public Path inputPath(String name)  { return inputDir.resolve(name); }
    public Path resultPath(String name) { return resultDir.resolve(name); }
}