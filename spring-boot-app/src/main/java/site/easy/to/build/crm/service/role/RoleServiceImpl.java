package site.easy.to.build.crm.service.role;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import site.easy.to.build.crm.entity.Role;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.repository.RoleRepository;
import site.easy.to.build.crm.repository.UserRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class RoleServiceImpl implements RoleService{

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;

    @Autowired
    public RoleServiceImpl(RoleRepository roleRepository, UserRepository userRepository) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
    }

    @Override
    public List<Role> getAllRoles() {
        return roleRepository.findAll();
    }

    @Override
    public Role findByName(String name) {
        return roleRepository.findByName(name);
    }

    @Override
    public Optional<Role> findById(int RoleId) {
        return roleRepository.findById(RoleId);
    }

    @Override
    public void assignRole(int userId, String roleName) {
        User user = userRepository.findById(userId);
        Role role = roleRepository.findByName(roleName);
        if (user == null || role == null) {
            throw new IllegalArgumentException("User or role not found");
        }
        user.setRoles(new ArrayList<>(List.of(role)));
        userRepository.save(user);
    }
}
