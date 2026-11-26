package com.example.pgvector.repository;

import com.example.pgvector.domain.User;
import io.hypersistence.utils.spring.repository.BaseJpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserRepository extends BaseJpaRepository<User, Long> {
    @Query("SELECT u FROM User u ORDER BY u.id")
    List<User> findAllOrdered();
}
