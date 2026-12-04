package com.ward.hospital.service;

import com.ward.hospital.domain.SupportFaqEntry;
import com.ward.hospital.dto.support.SupportFaqEntryRequest;
import com.ward.hospital.dto.support.SupportFaqEntryResponse;
import com.ward.hospital.exception.NotFoundException;
import com.ward.hospital.repository.SupportFaqEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class SupportFaqService {

    private final SupportFaqEntryRepository repository;

    public SupportFaqService(SupportFaqEntryRepository repository) {
        this.repository = repository;
    }

    public List<SupportFaqEntryResponse> findAll() {
        return repository.findAllByOrderByCreatedAtAscIdAsc().stream()
                .map(SupportFaqEntryResponse::from)
                .toList();
    }

    @Transactional
    public SupportFaqEntryResponse create(SupportFaqEntryRequest request) {
        return SupportFaqEntryResponse.from(repository.save(
                new SupportFaqEntry(request.question().trim(), request.answer().trim())));
    }

    @Transactional
    public SupportFaqEntryResponse update(Long id, SupportFaqEntryRequest request) {
        SupportFaqEntry entry = findEntry(id);
        entry.update(request.question().trim(), request.answer().trim());
        return SupportFaqEntryResponse.from(entry);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findEntry(id));
    }

    private SupportFaqEntry findEntry(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Запись FAQ не найдена"));
    }
}
