package com.harborflow.authorization;

import com.harborflow.common.exception.ForbiddenOperationException;
import com.harborflow.documents.repository.DocumentRepository;
import com.harborflow.vessels.repository.VesselRepository;
import com.harborflow.voyages.repository.VoyageRepository;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Aspect
@Component
public class AuthorizationAspect {
    private final PermissionService permissionService;
    private final VesselRepository vesselRepository;
    private final VoyageRepository voyageRepository;
    private final DocumentRepository documentRepository;

    public AuthorizationAspect(PermissionService permissionService, VesselRepository vesselRepository, VoyageRepository voyageRepository, DocumentRepository documentRepository) {
        this.permissionService = permissionService;
        this.vesselRepository = vesselRepository;
        this.voyageRepository = voyageRepository;
        this.documentRepository = documentRepository;
    }

    @Around("@annotation(requiresOrgRole)")
    public Object requireOrgRole(ProceedingJoinPoint joinPoint, RequiresOrgRole requiresOrgRole) throws Throwable {
        UUID orgId = firstUuidArgument(joinPoint.getArgs());
        permissionService.requireAnyOrgRole(orgId, requiresOrgRole.value());
        return joinPoint.proceed();
    }

    @Around("@annotation(com.harborflow.authorization.RequiresVesselAccess)")
    public Object requireVesselAccess(ProceedingJoinPoint joinPoint) throws Throwable {
        UUID[] ids = firstTwoUuidArguments(joinPoint.getArgs());
        if (!vesselRepository.existsByIdAndOrganizationId(ids[1], ids[0])) {
            throw new ForbiddenOperationException("No vessel access for " + ids[1]);
        }
        return joinPoint.proceed();
    }

    @Around("@annotation(com.harborflow.authorization.RequiresVoyageAccess)")
    public Object requireVoyageAccess(ProceedingJoinPoint joinPoint) throws Throwable {
        UUID[] ids = firstTwoUuidArguments(joinPoint.getArgs());
        if (!voyageRepository.existsByIdAndOrganizationId(ids[1], ids[0])) {
            throw new ForbiddenOperationException("No voyage access for " + ids[1]);
        }
        return joinPoint.proceed();
    }

    @Around("@annotation(com.harborflow.authorization.RequiresDocumentAccess)")
    public Object requireDocumentAccess(ProceedingJoinPoint joinPoint) throws Throwable {
        UUID[] ids = firstTwoUuidArguments(joinPoint.getArgs());
        if (!documentRepository.existsByIdAndOrganizationId(ids[1], ids[0])) {
            throw new ForbiddenOperationException("No document access for " + ids[1]);
        }
        return joinPoint.proceed();
    }

    private UUID firstUuidArgument(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof UUID uuid) {
                return uuid;
            }
        }
        throw new IllegalArgumentException("Secured service method must receive orgId as UUID argument");
    }

    private UUID[] firstTwoUuidArguments(Object[] args) {
        UUID[] ids = new UUID[2];
        int index = 0;
        for (Object arg : args) {
            if (arg instanceof UUID uuid) {
                ids[index++] = uuid;
                if (index == 2) {
                    return ids;
                }
            }
        }
        throw new IllegalArgumentException("Object access check requires orgId and objectId UUID arguments");
    }
}
