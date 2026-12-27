const EMAIL_PATTERN=/^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateAuthForm({email='',displayName='',password=''},register){
  const errors={};
  const normalizedEmail=email.trim();
  if(!normalizedEmail)errors.email='Enter your email address.';
  else if(normalizedEmail.length>254)errors.email='Email must be 254 characters or fewer.';
  else if(!EMAIL_PATTERN.test(normalizedEmail))errors.email='Enter a valid email address.';

  if(register){
    const name=displayName.trim();
    if(!name)errors.displayName='Enter your full name.';
    else if(name.length>100)errors.displayName='Name must be 100 characters or fewer.';
    if(!password)errors.password='Enter a password.';
    else if(password.length<12)errors.password='Password must be at least 12 characters.';
  }else if(!password){
    errors.password='Enter your password.';
  }

  if(password.length>72)errors.password='Password must be 72 characters or fewer.';
  else if(new TextEncoder().encode(password).length>72)errors.password='Password must be at most 72 UTF-8 bytes.';
  return errors;
}
