package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.SubjectDao
import com.viknikux.belltime.data.entity.Subject
import kotlinx.coroutines.flow.Flow

class SubjectRepository(private val subjectDao: SubjectDao) {
    val allSubjects: Flow<List<Subject>> = subjectDao.getAllSubjects()

    suspend fun getSubjectById(id: Long): Subject? = subjectDao.getSubjectById(id)

    suspend fun insertSubject(subject: Subject): Long = subjectDao.insertSubject(subject)

    suspend fun insertSubjects(subjects: List<Subject>): List<Long> = subjectDao.insertSubjects(subjects)

    suspend fun updateSubject(subject: Subject) = subjectDao.updateSubject(subject)

    suspend fun deleteSubject(subject: Subject) = subjectDao.deleteSubject(subject)

    suspend fun deleteSubjectById(id: Long) = subjectDao.deleteSubjectById(id)
}
