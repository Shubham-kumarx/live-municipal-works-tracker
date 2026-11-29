package com.municipal.tracker.repository;
import com.municipal.tracker.model.Ward;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.List;
import  java.util.Optional;
@Repository
public interface WardRepository extends JpaRepository<Ward, Long>{
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Ward> findLockedById(Long id);
    Optional<Ward> findByWardNumber(String wardNumber);
    List<Ward> findByCity(String city);
    List<Ward> findByActiveTrue();
    boolean existsByWardNumber(String wardNumber);
}
