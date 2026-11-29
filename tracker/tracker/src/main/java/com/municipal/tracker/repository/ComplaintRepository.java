package com.municipal.tracker.repository;

import com.municipal.tracker.model.Complaint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

import java.util.List;

@Repository
public interface ComplaintRepository extends JpaRepository<Complaint, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Complaint> findLockedById(Long id);
    List<Complaint> findByDuplicateOfIdOrderByIdAsc(Long id);
    long countByDuplicateOfId(Long id);
    @Query("select count(distinct c.reportingUser.id) from Complaint c where c.id = :id or c.duplicateOfId = :id")
    long countDistinctReportersInGroup(@Param("id") Long id);
    List<Complaint> findByReportingUserIdOrderByCreatedAtDesc(Long reportingUserId);
    List<Complaint> findByMunicipalProjectId(Long municipalProjectId);
    List<Complaint> findByMunicipalProjectIdOrderByCreatedAtDesc(Long municipalProjectId);
    List<Complaint> findByMunicipalProjectIdIn(List<Long> municipalProjectIds);
    List<Complaint> findAllByOrderByCreatedAtDesc();
    @Query("select c from Complaint c where coalesce(c.ward.id, c.reportingUser.ward.id) = :wardId order by c.createdAt desc")
    List<Complaint> findByReportingUserWardIdOrderByCreatedAtDesc(@Param("wardId") Long wardId);
}
