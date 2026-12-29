package com.mnjlabs.zoheret.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mnjlabs.zoheret.domain.City;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface CityRepository extends JpaRepository<City, String> {

    @Query("""
            select c from City c
            where lower(c.nameHe) = lower(:name) or lower(c.nameRu) = lower(:name) or lower(c.nameEn) = lower(:name)
            order by c.code limit 1""")
    Optional<City> findByAnyName(String name);
}
